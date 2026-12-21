-- Reference schema for IskoEats on MySQL/TiDB.
-- This file is for review or fresh-database setup; the application does not execute it.
-- Runtime schema updates remain managed by Hibernate (spring.jpa.hibernate.ddl-auto=update).

CREATE DATABASE IF NOT EXISTS iskoeats;
USE iskoeats;

CREATE TABLE IF NOT EXISTS accounts (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(35) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(20) NOT NULL,
    student_number VARCHAR(40) NULL,
    stall_name VARCHAR(120) NULL,
    gcash_number VARCHAR(11) NULL,
    stall_number INT NULL,
    stall_description VARCHAR(39) NULL,
    opening_hours VARCHAR(40) NULL,
    map_x DOUBLE NULL,
    map_y DOUBLE NULL,
    status VARCHAR(20) NOT NULL,
    deletion_scheduled_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_accounts_email UNIQUE (email),
    CONSTRAINT uk_accounts_student_number UNIQUE (student_number)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS login_handoffs (
    token_hash VARCHAR(64) NOT NULL,
    account_id BIGINT NOT NULL,
    role VARCHAR(20) NOT NULL,
    target_api_host VARCHAR(253) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    consumed_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (token_hash),
    INDEX idx_login_handoffs_expires_at (expires_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS customer_orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    customer_id BIGINT NULL,
    vendor_id BIGINT NULL,
    customer_name VARCHAR(100) NOT NULL,
    vendor_name VARCHAR(120) NOT NULL,
    gcash_number VARCHAR(11) NOT NULL,
    pickup_at DATETIME(6) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    vendor_first_displayed_at TIMESTAMP(6) NULL,
    status VARCHAR(20) NOT NULL,
    proof_file_name VARCHAR(255) NOT NULL,
    proof_content_type VARCHAR(30) NOT NULL,
    proof_content LONGBLOB NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_customer_orders_customer_id (customer_id),
    INDEX idx_customer_orders_vendor_id (vendor_id),
    CONSTRAINT fk_customer_orders_customer
        FOREIGN KEY (customer_id) REFERENCES accounts (id),
    CONSTRAINT fk_customer_orders_vendor
        FOREIGN KEY (vendor_id) REFERENCES accounts (id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS customer_order_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    food_id BIGINT NOT NULL,
    food_name VARCHAR(25) NOT NULL,
    unit_price DECIMAL(10, 2) NOT NULL,
    quantity INT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_customer_order_items_order
        FOREIGN KEY (order_id) REFERENCES customer_orders (id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS food_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    vendor_id BIGINT NOT NULL,
    name VARCHAR(25) NOT NULL,
    food_desc VARCHAR(46) NOT NULL,
    price DECIMAL(10, 2) NOT NULL,
    stock INT NOT NULL,
    image LONGTEXT NOT NULL,
    halal BOOLEAN NOT NULL,
    vegan BOOLEAN NOT NULL,
    available BOOLEAN NOT NULL,
    availability_disabled_by_stock BOOLEAN NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_food_items_vendor_id (vendor_id),
    CONSTRAINT fk_food_items_vendor
        FOREIGN KEY (vendor_id) REFERENCES accounts (id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS food_item_allergens (
    food_id BIGINT NOT NULL,
    position INT NOT NULL,
    allergen VARCHAR(30) NOT NULL,
    PRIMARY KEY (food_id, position),
    CONSTRAINT fk_food_item_allergens_food
        FOREIGN KEY (food_id) REFERENCES food_items (id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS vendor_food_history (
    id BIGINT NOT NULL AUTO_INCREMENT,
    vendor_id BIGINT NOT NULL,
    action VARCHAR(10) NOT NULL,
    food_name VARCHAR(25) NOT NULL,
    detail VARCHAR(120) NOT NULL,
    vendor_name VARCHAR(100) NOT NULL,
    stall_name VARCHAR(120) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_vendor_food_history_vendor_created (vendor_id, created_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS vendor_documents (
    id BIGINT NOT NULL AUTO_INCREMENT,
    vendor_id BIGINT NOT NULL,
    document_type VARCHAR(30) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(50) NOT NULL,
    size_bytes BIGINT NOT NULL,
    content LONGBLOB NOT NULL,
    uploaded_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_vendor_documents_vendor_type UNIQUE (vendor_id, document_type),
    INDEX idx_vendor_documents_vendor_id (vendor_id),
    CONSTRAINT fk_vendor_documents_vendor
        FOREIGN KEY (vendor_id) REFERENCES accounts (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS admin_vendor_notices (
    id BIGINT NOT NULL AUTO_INCREMENT,
    vendor_id BIGINT NOT NULL,
    message TEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    dismissed_at TIMESTAMP(6) NULL,
    PRIMARY KEY (id),
    INDEX idx_admin_vendor_notices_vendor_expiry (vendor_id, expires_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS refund_requests (
    id BIGINT NOT NULL AUTO_INCREMENT,
    customer_id BIGINT NOT NULL,
    vendor_id BIGINT NOT NULL,
    customer_name VARCHAR(100) NOT NULL,
    vendor_name VARCHAR(120) NOT NULL,
    gcash_number VARCHAR(11) NOT NULL,
    reference_number VARCHAR(50) NULL,
    gcash_name VARCHAR(100) NULL,
    message TEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_refund_requests_vendor_expiry (vendor_id, expires_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS support_reports (
    id BIGINT NOT NULL AUTO_INCREMENT,
    sender_name VARCHAR(120) NOT NULL,
    sender_email VARCHAR(254) NOT NULL,
    sender_role VARCHAR(20) NOT NULL,
    stall_name VARCHAR(150) NULL,
    type VARCHAR(100) NOT NULL,
    message TEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;
