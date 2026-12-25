-- OfficeStock initial D1 schema

CREATE TABLE IF NOT EXISTS office_settings (
  key TEXT PRIMARY KEY,
  value TEXT NOT NULL,
  updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS staff_users (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  role TEXT NOT NULL CHECK (role IN ('ADMIN', 'STAFF')),
  has_pin INTEGER NOT NULL DEFAULT 0,
  pin_hash TEXT,
  active INTEGER NOT NULL DEFAULT 1,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_staff_active ON staff_users(active, name);

CREATE TABLE IF NOT EXISTS sessions (
  token_hash TEXT PRIMARY KEY,
  staff_id TEXT NOT NULL,
  device_name TEXT NOT NULL DEFAULT '',
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  revoked INTEGER NOT NULL DEFAULT 0,
  FOREIGN KEY (staff_id) REFERENCES staff_users(id)
);

CREATE INDEX IF NOT EXISTS idx_sessions_staff ON sessions(staff_id, revoked);

CREATE TABLE IF NOT EXISTS photos (
  id TEXT PRIMARY KEY,
  mime_type TEXT NOT NULL DEFAULT 'image/jpeg',
  data_base64 TEXT NOT NULL,
  size_bytes INTEGER NOT NULL,
  created_by_staff_id TEXT NOT NULL DEFAULT '',
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS locations (
  id TEXT PRIMARY KEY,
  parent_id TEXT,
  level TEXT NOT NULL CHECK (level IN ('ZONE', 'RACK', 'BIN')),
  name TEXT NOT NULL,
  code TEXT NOT NULL DEFAULT '',
  qr_code TEXT NOT NULL,
  notes TEXT NOT NULL DEFAULT '',
  photo_id TEXT,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  deleted_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_locations_parent ON locations(parent_id, deleted_at);
CREATE INDEX IF NOT EXISTS idx_locations_qr ON locations(qr_code);
CREATE INDEX IF NOT EXISTS idx_locations_updated ON locations(updated_at);

CREATE TABLE IF NOT EXISTS products (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  sku TEXT NOT NULL DEFAULT '',
  barcode TEXT NOT NULL DEFAULT '',
  category TEXT NOT NULL DEFAULT 'General',
  unit TEXT NOT NULL DEFAULT 'pcs',
  min_quantity INTEGER NOT NULL DEFAULT 0,
  notes TEXT NOT NULL DEFAULT '',
  photo_id TEXT,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  deleted_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_products_barcode ON products(barcode);
CREATE INDEX IF NOT EXISTS idx_products_updated ON products(updated_at);

CREATE TABLE IF NOT EXISTS stock_balances (
  id TEXT PRIMARY KEY,
  product_id TEXT NOT NULL,
  location_id TEXT NOT NULL,
  quantity INTEGER NOT NULL DEFAULT 0,
  updated_at INTEGER NOT NULL,
  UNIQUE(product_id, location_id)
);

CREATE INDEX IF NOT EXISTS idx_balances_product ON stock_balances(product_id);
CREATE INDEX IF NOT EXISTS idx_balances_location ON stock_balances(location_id);

CREATE TABLE IF NOT EXISTS stock_movements (
  id TEXT PRIMARY KEY,
  product_id TEXT NOT NULL,
  product_name TEXT NOT NULL,
  type TEXT NOT NULL CHECK (type IN ('IN', 'OUT', 'MOVE', 'ADJUST')),
  quantity_delta INTEGER NOT NULL,
  from_location_id TEXT,
  from_location_label TEXT NOT NULL DEFAULT '',
  to_location_id TEXT,
  to_location_label TEXT NOT NULL DEFAULT '',
  reason TEXT NOT NULL DEFAULT '',
  staff_id TEXT NOT NULL,
  staff_name TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_movements_product ON stock_movements(product_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_movements_created ON stock_movements(created_at DESC);
