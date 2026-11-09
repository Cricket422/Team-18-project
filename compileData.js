const fs = require('fs');
const path = require('path');

const openDbPath = path.join(__dirname, 'buildcores-open-db', 'open-db');
const outputPath = path.join(__dirname, 'ai_knowledge_base.txt');

function compileData() {
    let combinedText = "BUILDCORES COMPONENT DATABASE (CPU, Memory, Storage, GPU)\n\n";
    const categories = fs.readdirSync(openDbPath);

    categories.forEach(category => {
        const categoryPath = path.join(openDbPath, category);

        if (fs.statSync(categoryPath).isDirectory()) {
            // Normalize category name to lowercase to safely match folder variations 
            // (e.g., 'CPU', 'GPU', 'RAM', 'Memory', 'Storage', 'SSD', 'HDD')
            const lowerCategory = category.toLowerCase();
            const isTargetCategory = ['cpu', 'gpu', 'memory', 'ram', 'storage', 'ssd', 'hdd'].some(target =>
                lowerCategory.includes(target)
            );

            if (!isTargetCategory) return; // Skip any category not in the target list

            combinedText += `=== CATEGORY: ${category} ===\n`;

            const files = fs.readdirSync(categoryPath);
            files.forEach(file => {
                if (file.endsWith('.json')) {
                    const filePath = path.join(categoryPath, file);
                    const rawData = fs.readFileSync(filePath, 'utf8');
                    const item = JSON.parse(rawData);

                    // Flatten key details into readable text sentences for the AI
                    combinedText += `- Product: ${item.metadata?.manufacturer} ${item.metadata?.series} (${item.metadata?.variant})\n`;
                    combinedText += `  Specs: ${JSON.stringify(item.specs || item)}\n\n`;
                }
            });
        }
    });

    fs.writeFileSync(outputPath, combinedText, 'utf8');
    console.log(`Knowledge base compiled successfully into ${outputPath}`);
}

compileData();