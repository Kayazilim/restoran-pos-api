package com.restoran.pos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

/**
 * Restorandaki masa. Masaya atanan garson, o masanın sipariş ve adisyonlarının "sahibidir".
 */
@Entity
@Table(name = "restaurant_tables")
public class RestaurantTable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "table_number", nullable = false, unique = true)
    private Integer tableNumber;

    @Column(name = "capacity", nullable = false)
    private Integer capacity;

    @Column(name = "location", length = 50)
    private String location;

    @Column(name = "active", nullable = false)
    private boolean active;

    /** Atanmış garsonun kimlik servisindeki kimliği; ad yalnızca görüntüleme kopyasıdır. */
    @Column(name = "waiter_sub", length = 36)
    private String waiterSub;

    @Column(name = "waiter_name", length = 100)
    private String waiterName;

    /** Masanın QR müşteri hesabının kimlik servisindeki kimliği. */
    @Column(name = "customer_sub", unique = true, length = 36)
    private String customerSub;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RestaurantTable() {
        // JPA için gerekli
    }

    public RestaurantTable(Integer tableNumber, Integer capacity, String location, boolean active) {
        this.tableNumber = tableNumber;
        this.capacity = capacity;
        this.location = location;
        this.active = active;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Integer getTableNumber() {
        return tableNumber;
    }

    public void setTableNumber(Integer tableNumber) {
        this.tableNumber = tableNumber;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getWaiterSub() {
        return waiterSub;
    }

    public String getWaiterName() {
        return waiterName;
    }

    /** İkisi birlikte değişir; null atama garsonu kaldırır. */
    public void assignWaiter(String waiterSub, String waiterName) {
        this.waiterSub = waiterSub;
        this.waiterName = waiterName;
    }

    public String getCustomerSub() {
        return customerSub;
    }

    public void setCustomerSub(String customerSub) {
        this.customerSub = customerSub;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
