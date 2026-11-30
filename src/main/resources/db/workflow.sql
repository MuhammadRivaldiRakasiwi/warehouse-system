-- Additive migration. Existing transactions and balances are retained.
CREATE TABLE IF NOT EXISTS ws_lock (id INT PRIMARY KEY);
CREATE TABLE IF NOT EXISTS ws_migrations (version INT PRIMARY KEY, applied_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
CREATE TABLE IF NOT EXISTS ws_disabled_users (
 user_id INT PRIMARY KEY,
 reason TEXT NOT NULL,
 disabled_by INT NOT NULL,
 disabled_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS ws_tasks (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 reference_no VARCHAR(64) NOT NULL UNIQUE,
 kind VARCHAR(10) NOT NULL,
 status VARCHAR(40) NOT NULL,
 item_id INT NOT NULL,
 supplier_id INT,
 assigned_to INT NOT NULL,
 created_by INT NOT NULL,
 planned_qty INT NOT NULL,
 actual_qty INT,
 location_id INT,
 transaction_date DATE NOT NULL,
 unit_price DECIMAL(18,2) NOT NULL DEFAULT 0,
 item_condition VARCHAR(20) NOT NULL DEFAULT 'Baik',
 destination VARCHAR(255),
 recipient VARCHAR(255),
 notes TEXT,
 report_notes TEXT,
 review_notes TEXT,
 serial_text TEXT,
 po_reference VARCHAR(64),
 destination_location_id INT,
 stock_deducted BOOLEAN NOT NULL DEFAULT FALSE,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 reported_at TIMESTAMP,
 reviewed_at TIMESTAMP,
 reviewed_by INT,
 completed_at TIMESTAMP
);
CREATE TABLE IF NOT EXISTS ws_batches (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 item_id INT NOT NULL,
 location_id INT NOT NULL,
 receipt_ref VARCHAR(64) NOT NULL,
 received_at TIMESTAMP NOT NULL,
 qty INT NOT NULL,
 reserved_qty INT NOT NULL DEFAULT 0,
 legacy_opening BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE TABLE IF NOT EXISTS ws_picks (
 task_id BIGINT NOT NULL,
 batch_id BIGINT NOT NULL,
 qty INT NOT NULL,
 PRIMARY KEY (task_id, batch_id)
);
CREATE TABLE IF NOT EXISTS ws_serials (
 serial_no VARCHAR(120) PRIMARY KEY,
 item_id INT NOT NULL,
 receipt_task_id BIGINT NOT NULL,
 batch_id BIGINT,
 reserved_task_id BIGINT,
 status VARCHAR(20) NOT NULL
);
CREATE TABLE IF NOT EXISTS ws_task_serials (
 task_id BIGINT NOT NULL,
 batch_id BIGINT NOT NULL,
 serial_no VARCHAR(120) NOT NULL,
 PRIMARY KEY(task_id, serial_no)
);
CREATE TABLE IF NOT EXISTS ws_evidence (
 task_id BIGINT PRIMARY KEY,
 file_name VARCHAR(255) NOT NULL,
 file_data MEDIUMBLOB NOT NULL,
 uploaded_by INT NOT NULL,
 uploaded_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS ws_events (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 task_id BIGINT,
 reference_no VARCHAR(64) NOT NULL,
 actor_id INT NOT NULL,
 action VARCHAR(64) NOT NULL,
 detail TEXT NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
