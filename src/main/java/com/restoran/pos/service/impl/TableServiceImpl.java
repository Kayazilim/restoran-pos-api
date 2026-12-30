package com.restoran.pos.service.impl;

import com.restoran.pos.dto.table.QrCredentialsResponse;
import com.restoran.pos.dto.table.TableCreateRequest;
import com.restoran.pos.dto.table.TableCreatedResponse;
import com.restoran.pos.dto.table.TablePatchRequest;
import com.restoran.pos.dto.table.TableResponse;
import com.restoran.pos.dto.table.TableUpdateRequest;
import com.restoran.pos.entity.RestaurantTable;
import com.restoran.pos.exception.BadRequestException;
import com.restoran.pos.exception.ConflictException;
import com.restoran.pos.exception.ResourceNotFoundException;
import com.restoran.pos.identity.IdentityClient;
import com.restoran.pos.identity.IdentityUser;
import com.restoran.pos.identity.TableAccount;
import com.restoran.pos.repository.BillRepository;
import com.restoran.pos.repository.RestaurantTableRepository;
import com.restoran.pos.security.AccessPolicy;
import com.restoran.pos.security.CurrentUser;
import com.restoran.pos.security.Permissions;
import com.restoran.pos.security.SystemRoles;
import com.restoran.pos.service.TableService;
import com.restoran.pos.util.PatchGuard;
import com.restoran.pos.util.Texts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Set;

/**
 * Masa yönetimi. Her masanın kimlik servisinde "masa-{numara}" adlı, MUSTERI rolünde bir hesabı vardır; masadaki
 * QR kod bu hesabın kimlik bilgilerini taşır, ana API yalnızca hesabın kimliğini (customer_sub) saklar.
 * <p>
 * İki sistem ayrı olduğundan yerel işlem geri alınırsa kimlik servisindeki değişiklik telafi edilir. Değiştiren
 * işlemler masa satırını kilitleyerek başlar (kilit sırasının ilk halkası).
 */
@Service
public class TableServiceImpl implements TableService {

    private static final Logger log = LoggerFactory.getLogger(TableServiceImpl.class);

    private final RestaurantTableRepository tableRepository;
    private final BillRepository billRepository;
    private final IdentityClient identityClient;
    private final AccessPolicy accessPolicy;
    private final String qrBaseUrl;

    public TableServiceImpl(RestaurantTableRepository tableRepository,
                            BillRepository billRepository,
                            IdentityClient identityClient,
                            AccessPolicy accessPolicy,
                            @Value("${pos.qr.base-url}") String qrBaseUrl) {
        this.tableRepository = tableRepository;
        this.billRepository = billRepository;
        this.identityClient = identityClient;
        this.accessPolicy = accessPolicy;
        this.qrBaseUrl = qrBaseUrl;
    }

    @Override
    @PreAuthorize("hasAuthority('" + Permissions.TABLE_READ + "')")
    @Transactional(readOnly = true)
    public List<TableResponse> findAll(CurrentUser user) {
        List<RestaurantTable> tables;
        if (user.isTableBound()) {
            tables = tableRepository.findById(user.tableId()).map(List::of).orElse(List.of());
        } else if (accessPolicy.hasAllTablesAccess(user)) {
            tables = tableRepository.findAll();
        } else {
            tables = tableRepository.findByWaiterSub(user.sub());
        }
        Set<Long> occupiedTableIds = billRepository.findTableIdsWithOpenBill();
        return tables.stream()
                .map(table -> TableResponse.from(table, occupiedTableIds.contains(table.getId())))
                .toList();
    }

    @Override
    @PreAuthorize("hasAuthority('" + Permissions.TABLE_READ + "')")
    @Transactional(readOnly = true)
    public TableResponse findById(Long id, CurrentUser user) {
        RestaurantTable table = getTable(id);
        accessPolicy.checkTableAccess(user, table);
        return toResponse(table);
    }

    @Override
    @PreAuthorize("hasAuthority('" + Permissions.TABLE_WRITE + "')")
    @Transactional
    public TableCreatedResponse create(TableCreateRequest request) {
        ensureTableNumberIsUnique(request.tableNumber(), null);
        RestaurantTable table = new RestaurantTable(request.tableNumber(), request.capacity(),
                Texts.trimToNull(request.location()), request.active() == null || request.active());
        assignWaiter(table, request.waiterSub());

        TableAccount account = createAccount(request.tableNumber());
        table.setCustomerSub(account.sub());
        tableRepository.save(table);
        return new TableCreatedResponse(TableResponse.from(table, false), qrCredentials(table, account));
    }

    @Override
    @PreAuthorize("hasAuthority('" + Permissions.TABLE_WRITE + "')")
    @Transactional
    public TableResponse update(Long id, TableUpdateRequest request) {
        RestaurantTable table = lockTable(id);
        assignWaiter(table, request.waiterSub());
        changeTableNumber(table, request.tableNumber());
        table.setCapacity(request.capacity());
        table.setLocation(Texts.trimToNull(request.location()));
        table.setActive(request.active());
        return toResponse(tableRepository.update(table));
    }

    @Override
    @PreAuthorize("hasAuthority('" + Permissions.TABLE_WRITE + "')")
    @Transactional
    public TableResponse patch(Long id, TablePatchRequest request) {
        PatchGuard.ensureIdUnchanged(id, request.id());
        RestaurantTable table = lockTable(id);
        if (request.waiterSub() != null) {
            assignWaiter(table, request.waiterSub());
        }
        if (request.tableNumber() != null) {
            changeTableNumber(table, request.tableNumber());
        }
        if (request.capacity() != null) {
            table.setCapacity(request.capacity());
        }
        if (request.location() != null) {
            table.setLocation(Texts.trimToNull(request.location()));
        }
        if (request.active() != null) {
            table.setActive(request.active());
        }
        return toResponse(tableRepository.update(table));
    }

    @Override
    @PreAuthorize("hasAuthority('" + Permissions.TABLE_DELETE + "')")
    @Transactional
    public void delete(Long id) {
        RestaurantTable table = lockTable(id);
        if (billRepository.existsByTableId(id)) {
            throw new ConflictException("Sipariş/adisyon geçmişi olan masa silinemez; kullanımdan kaldırmak için "
                    + "'active' alanını false yapın.");
        }
        String customerSub = table.getCustomerSub();
        if (customerSub != null) {
            ensureIdentityReachable(customerSub);
        }
        tableRepository.delete(table);
        if (customerSub != null) {
            // Hesap, masa gerçekten silindikten (commit) sonra silinir: geri alınan silmede QR çalışmaya devam eder.
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    compensate("masa hesabını silme", () -> identityClient.deleteTableAccount(customerSub));
                }
            });
        }
    }

    @Override
    @PreAuthorize("hasAuthority('" + Permissions.TABLE_WRITE + "')")
    @Transactional
    public QrCredentialsResponse regenerateQrCode(Long id) {
        RestaurantTable table = lockTable(id);
        TableAccount account;
        if (table.getCustomerSub() == null) {
            account = createAccount(table.getTableNumber());
            table.setCustomerSub(account.sub());
            tableRepository.update(table);
        } else {
            // Eski QR anahtarı bu andan itibaren geçersizdir.
            account = identityClient.rotateTableSecret(table.getCustomerSub());
        }
        return qrCredentials(table, account);
    }

    /** Kimlik servisinde hesabı açar; yerel işlem geri alınırsa hesap silinir. */
    private TableAccount createAccount(int tableNumber) {
        TableAccount account = identityClient.createTableAccount(tableNumber);
        onRollback("oluşturulan masa hesabını silme", () -> identityClient.deleteTableAccount(account.sub()));
        return account;
    }

    private void changeTableNumber(RestaurantTable table, Integer newNumber) {
        int oldNumber = table.getTableNumber();
        if (newNumber == oldNumber) {
            return;
        }
        ensureTableNumberIsUnique(newNumber, table.getId());
        String customerSub = table.getCustomerSub();
        if (customerSub != null) {
            identityClient.renameTableAccount(customerSub, newNumber);
            onRollback("masa hesabının adını geri alma",
                    () -> identityClient.renameTableAccount(customerSub, oldNumber));
        }
        table.setTableNumber(newNumber);
    }

    /** Garson değişmiyorsa kimlik servisine gidilmez; değişiyorsa rolü ve aktifliği orada doğrulanır. */
    private void assignWaiter(RestaurantTable table, String waiterSub) {
        if (waiterSub == null) {
            table.assignWaiter(null, null);
            return;
        }
        if (waiterSub.equals(table.getWaiterSub())) {
            return;
        }
        IdentityUser waiter = identityClient.findUser(waiterSub);
        if (!waiter.roles().contains(SystemRoles.GARSON)) {
            throw new BadRequestException("Kullanıcı (sub=" + waiterSub + ") GARSON rolünde değil; masaya atanamaz.");
        }
        if (!waiter.enabled()) {
            throw new BadRequestException("Pasif kullanıcı (sub=" + waiterSub + ") masaya atanamaz.");
        }
        table.assignWaiter(waiterSub, waiter.fullName());
    }

    /** Silmeden önce kimlik servisinin yanıt verdiğini doğrular; kapalıysa hiçbir şey değişmez (503). */
    private void ensureIdentityReachable(String customerSub) {
        try {
            identityClient.findUser(customerSub);
        } catch (ResourceNotFoundException ex) {
            log.debug("Silinecek masanın hesabı kimlik servisinde zaten yok.");
        }
    }

    private static void onRollback(String action, Runnable compensation) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    compensate(action, compensation);
                }
            }
        });
    }

    private static void compensate(String action, Runnable compensation) {
        try {
            compensation.run();
        } catch (RuntimeException ex) {
            // Asıl sonuç değişmez; yönetici kimlik servisindeki hesabı elle düzeltebilir.
            log.error("Kimlik servisinde {} başarısız: {}", action, ex.getClass().getSimpleName());
        }
    }

    private QrCredentialsResponse qrCredentials(RestaurantTable table, TableAccount account) {
        return QrCredentialsResponse.of(table.getTableNumber(), account.username(), account.secret(), qrBaseUrl);
    }

    private void ensureTableNumberIsUnique(Integer tableNumber, Long excludeId) {
        if (tableRepository.existsByTableNumber(tableNumber, excludeId)) {
            throw new ConflictException("Bu numarada bir masa zaten var: " + tableNumber);
        }
    }

    private RestaurantTable getTable(Long id) {
        return tableRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Masa", id));
    }

    private RestaurantTable lockTable(Long id) {
        return tableRepository.findByIdForUpdate(id).orElseThrow(() -> ResourceNotFoundException.of("Masa", id));
    }

    private TableResponse toResponse(RestaurantTable table) {
        return TableResponse.from(table, billRepository.findTableIdsWithOpenBill().contains(table.getId()));
    }
}
