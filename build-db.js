const Database = require('better-sqlite3');
const fs = require('fs');
const path = require('path');

const dbPath = path.join(__dirname, 'hardware.db');
if (fs.existsSync(dbPath)) fs.unlinkSync(dbPath);
const db = new Database(dbPath);

db.exec(`
    CREATE TABLE products (id INTEGER PRIMARY KEY, category TEXT, name TEXT, specs TEXT);
    CREATE VIRTUAL TABLE products_fts USING fts5(name, category, specs, content='products', content_rowid='id');
`);

const insert = db.prepare('INSERT INTO products (category, name, specs) VALUES (?, ?, ?)');
let category = "", name = "", count = 0;

const load = db.transaction(() => {
    for (const line of fs.readFileSync(path.join(__dirname, 'ai_knowledge_base.txt'), 'utf8').split('\n')) {
        if (line.startsWith('=== CATEGORY:')) {
            category = line.replace('=== CATEGORY:', '').replace('===', '').trim();
        } else if (line.startsWith('- Product:')) {
            name = line.replace('- Product:', '').trim();
        } else if (line.startsWith('  Specs: ')) {
            try {
                const d = JSON.parse(line.slice(9));
                delete d.identifiers;
                delete d.opendb_id;
                if (d.general_product_information) delete d.general_product_information.manufacturer_url;
                insert.run(category, (d.metadata && d.metadata.name) || name, JSON.stringify(d));
                count++;
            } catch (e) { /* skip malformed line */ }
        }
    }
});
load();

db.exec(`INSERT INTO products_fts(products_fts) VALUES('rebuild')`);
console.log(`Built hardware.db with ${count} products.`);