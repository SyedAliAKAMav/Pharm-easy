PRAGMA foreign_keys = ON;
CREATE TABLE IF NOT EXISTS products (id TEXT PRIMARY KEY, name TEXT NOT NULL, category TEXT NOT NULL, description TEXT NOT NULL, price_pence INTEGER NOT NULL CHECK(price_pence>=0), stock INTEGER NOT NULL CHECK(stock>=0));
CREATE TABLE IF NOT EXISTS orders (id INTEGER PRIMARY KEY AUTOINCREMENT, status TEXT NOT NULL CHECK(status IN ('Pending','Accepted','Ready','Collected','Declined')), total_pence INTEGER NOT NULL CHECK(total_pence>=0), created_at TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS order_items (order_id INTEGER NOT NULL REFERENCES orders(id), product_id TEXT NOT NULL REFERENCES products(id), quantity INTEGER NOT NULL CHECK(quantity BETWEEN 1 AND 10), unit_price_pence INTEGER NOT NULL CHECK(unit_price_pence>=0), PRIMARY KEY(order_id, product_id));
