CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE TABLE branches (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), branch_name VARCHAR(120) NOT NULL, branch_code VARCHAR(12) NOT NULL UNIQUE,
 location VARCHAR(120) NOT NULL, address TEXT, phone VARCHAR(30), branch_type VARCHAR(20) NOT NULL DEFAULT 'BRANCH', created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE users (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), full_name VARCHAR(160) NOT NULL, email VARCHAR(254) NOT NULL UNIQUE,
 phone VARCHAR(30), password_hash VARCHAR(100) NOT NULL, role VARCHAR(30) NOT NULL CHECK (role IN ('ADMIN','BRANCH_MANAGER','CUSTOMER')),
 branch_id UUID REFERENCES branches(id), created_at TIMESTAMPTZ NOT NULL DEFAULT now(), account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (account_status IN ('ACTIVE','DISABLED'))
);
CREATE TABLE drinks (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), drink_name VARCHAR(120) NOT NULL UNIQUE, description TEXT, category VARCHAR(80),
 unit_price NUMERIC(12,2) NOT NULL CHECK(unit_price >= 0), image_url TEXT, minimum_stock_level INTEGER NOT NULL DEFAULT 10 CHECK(minimum_stock_level >= 0),
 active_status BOOLEAN NOT NULL DEFAULT TRUE, created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE branch_inventory (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), branch_id UUID NOT NULL REFERENCES branches(id), drink_id UUID NOT NULL REFERENCES drinks(id),
 quantity_available INTEGER NOT NULL DEFAULT 0 CHECK(quantity_available >= 0), minimum_stock_level INTEGER NOT NULL DEFAULT 10 CHECK(minimum_stock_level >= 0), updated_at TIMESTAMPTZ NOT NULL DEFAULT now(), UNIQUE(branch_id,drink_id)
);
CREATE TABLE orders (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), order_number VARCHAR(32) NOT NULL UNIQUE, customer_id UUID NOT NULL REFERENCES users(id), branch_id UUID NOT NULL REFERENCES branches(id),
 total_amount NUMERIC(12,2) NOT NULL CHECK(total_amount >= 0), order_status VARCHAR(24) NOT NULL DEFAULT 'PENDING', payment_method VARCHAR(30) NOT NULL DEFAULT 'SIMULATED', payment_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
 order_date TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE order_items (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), order_id UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE, drink_id UUID NOT NULL REFERENCES drinks(id),
 quantity INTEGER NOT NULL CHECK(quantity > 0), unit_price NUMERIC(12,2) NOT NULL CHECK(unit_price >= 0), subtotal NUMERIC(12,2) NOT NULL CHECK(subtotal >= 0)
);
CREATE TABLE inventory_transactions (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), branch_id UUID NOT NULL REFERENCES branches(id), drink_id UUID NOT NULL REFERENCES drinks(id), transaction_type VARCHAR(30) NOT NULL,
 quantity_changed INTEGER NOT NULL, reference_id UUID, description TEXT, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE notifications (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), branch_id UUID REFERENCES branches(id), notification_type VARCHAR(40) NOT NULL, message TEXT NOT NULL, is_read BOOLEAN NOT NULL DEFAULT FALSE, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_inventory_branch_drink ON branch_inventory(branch_id,drink_id);
CREATE INDEX idx_orders_customer_date ON orders(customer_id,order_date DESC);
CREATE INDEX idx_orders_branch_date ON orders(branch_id,order_date DESC);
CREATE INDEX idx_order_items_order ON order_items(order_id);
CREATE INDEX idx_inventory_tx_date ON inventory_transactions(created_at DESC);
INSERT INTO branches(branch_name,branch_code,location,address,branch_type) VALUES
 ('Nairobi Headquarters','NBO','Nairobi','Nairobi, Kenya','HQ'),('Nakuru Branch','NKR','Nakuru','Nakuru, Kenya','BRANCH'),('Mombasa Branch','MBA','Mombasa','Mombasa, Kenya','BRANCH'),('Kisumu Branch','KSM','Kisumu','Kisumu, Kenya','BRANCH');
INSERT INTO drinks(drink_name,description,category,unit_price,minimum_stock_level) VALUES
 ('Coca-Cola','Carbonated soft drink','Soda',100.00,20),('Fanta Orange','Orange-flavoured soda','Soda',100.00,20),('Sprite','Lemon-lime soda','Soda',100.00,20),('Minute Maid','Fruit juice drink','Juice',150.00,15);
INSERT INTO branch_inventory(branch_id,drink_id,quantity_available,minimum_stock_level)
 SELECT b.id,d.id, CASE b.branch_code WHEN 'NBO' THEN 200 WHEN 'NKR' THEN 120 WHEN 'MBA' THEN 150 ELSE 80 END, d.minimum_stock_level FROM branches b CROSS JOIN drinks d;
