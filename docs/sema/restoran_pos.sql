CREATE TABLE `allergens` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `code` varchar(30) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `name` varchar(40) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKa23kmdnri6er8ga95a65h1bo6` (`code`),
  UNIQUE KEY `UK1tipxa3jfm7x5gcbqlmn6h7on` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `bills` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `closed_at` datetime(6) DEFAULT NULL,
  `closed_by_name` varchar(100) DEFAULT NULL,
  `closed_by_sub` varchar(36) DEFAULT NULL,
  `opened_at` datetime(6) NOT NULL,
  `paid_amount` decimal(12,2) NOT NULL,
  `status` enum('CLOSED','OPEN') NOT NULL,
  `total_amount` decimal(12,2) NOT NULL,
  `version` bigint NOT NULL,
  `table_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKe5002t1aauwrwqcochhc693c8` (`table_id`),
  CONSTRAINT `FKe5002t1aauwrwqcochhc693c8` FOREIGN KEY (`table_id`) REFERENCES `restaurant_tables` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `knowledge_documents` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `access_level` enum('GENEL','PERSONEL','YONETIM') NOT NULL DEFAULT 'GENEL',
  `code` varchar(20) DEFAULT NULL,
  `content` mediumtext NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `document_type` enum('ALLERGEN','MENU','POLICY','PROCEDURE') NOT NULL,
  `title` varchar(150) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKcutxvmfgxx5v6b4ncb3t9x0ml` (`title`),
  UNIQUE KEY `UKe0674ppa8l9sjvd15554ls6m9` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `order_items` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `line_total` decimal(12,2) NOT NULL,
  `note` varchar(200) DEFAULT NULL,
  `product_name` varchar(100) NOT NULL,
  `quantity` int NOT NULL,
  `unit_price` decimal(10,2) NOT NULL,
  `order_id` bigint NOT NULL,
  `product_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKbioxgbv59vetrxe0ejfubep1w` (`order_id`),
  KEY `FKocimc7dtr037rh4ls4l95nlfi` (`product_id`),
  CONSTRAINT `FKbioxgbv59vetrxe0ejfubep1w` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`),
  CONSTRAINT `FKocimc7dtr037rh4ls4l95nlfi` FOREIGN KEY (`product_id`) REFERENCES `products` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `order_reviews` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `analyzed_at` datetime(6) DEFAULT NULL,
  `category` enum('AMBIYANS','DIGER','FIYAT','HIJYEN','LEZZET','SERVIS') DEFAULT NULL,
  `comment` varchar(1000) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `owner_name` varchar(100) NOT NULL,
  `owner_sub` varchar(36) NOT NULL,
  `rating` int NOT NULL,
  `sentiment` enum('NEGATIF','NOTR','POZITIF') DEFAULT NULL,
  `summary` varchar(200) DEFAULT NULL,
  `updated_at` datetime(6) NOT NULL,
  `version` bigint NOT NULL,
  `order_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK47luv1v5wdmtm40rpbqrr2x65` (`order_id`),
  CONSTRAINT `FKejq2ik6sp8jo71cfdf1v0w5vh` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `orders` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `channel` enum('QR_MENU','WAITER') NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `idempotency_key` varchar(100) DEFAULT NULL,
  `note` varchar(500) DEFAULT NULL,
  `owner_name` varchar(100) NOT NULL,
  `owner_sub` varchar(36) NOT NULL,
  `status` enum('CONFIRMED','PREPARING','READY') NOT NULL,
  `total_amount` decimal(12,2) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `version` bigint NOT NULL,
  `bill_id` bigint NOT NULL,
  `table_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKd1kkvl4hi9hp3peub1umk2xeo` (`idempotency_key`),
  KEY `FK3dqe88rim46vdltxjdeo8lvi5` (`bill_id`),
  KEY `FK8nathddqyn5kpjldujiu5lhhv` (`table_id`),
  CONSTRAINT `FK3dqe88rim46vdltxjdeo8lvi5` FOREIGN KEY (`bill_id`) REFERENCES `bills` (`id`),
  CONSTRAINT `FK8nathddqyn5kpjldujiu5lhhv` FOREIGN KEY (`table_id`) REFERENCES `restaurant_tables` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `payments` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` decimal(12,2) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `idempotency_key` varchar(100) NOT NULL,
  `method` enum('CARD','CASH') NOT NULL,
  `received_by_name` varchar(100) NOT NULL,
  `received_by_sub` varchar(36) NOT NULL,
  `bill_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKj4pdqn1207fuhx2gybp1ue799` (`idempotency_key`),
  KEY `FK9565r6579khpdjxnyla0l2ycd` (`bill_id`),
  CONSTRAINT `FK9565r6579khpdjxnyla0l2ycd` FOREIGN KEY (`bill_id`) REFERENCES `bills` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `product_allergens` (
  `product_id` bigint NOT NULL,
  `allergen_id` bigint NOT NULL,
  PRIMARY KEY (`product_id`,`allergen_id`),
  KEY `FK95v23b3wm2nnbjks4up3gwvkg` (`allergen_id`),
  CONSTRAINT `FK95v23b3wm2nnbjks4up3gwvkg` FOREIGN KEY (`allergen_id`) REFERENCES `allergens` (`id`),
  CONSTRAINT `FKps3ek2a1xvrk0h8dqaqn29hb1` FOREIGN KEY (`product_id`) REFERENCES `products` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `products` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `active` bit(1) NOT NULL,
  `category` varchar(50) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `description` varchar(500) DEFAULT NULL,
  `discounted_price` decimal(10,2) DEFAULT NULL,
  `name` varchar(100) NOT NULL,
  `price` decimal(10,2) NOT NULL,
  `stock_quantity` int NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `version` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKo61fmio5yukmmiqgnxf8pnavn` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `restaurant_tables` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `active` bit(1) NOT NULL,
  `capacity` int NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `customer_sub` varchar(36) DEFAULT NULL,
  `location` varchar(50) DEFAULT NULL,
  `table_number` int NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `version` bigint NOT NULL,
  `waiter_name` varchar(100) DEFAULT NULL,
  `waiter_sub` varchar(36) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK1t9vy8tg8eidmfw4k887ibeu1` (`table_number`),
  UNIQUE KEY `UKmoo0m6weej08ulxh6hnmmr06p` (`customer_sub`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
