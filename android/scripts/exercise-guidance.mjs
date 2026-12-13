import { readdirSync, mkdirSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { exportMuscleMap } from './muscle-map.mjs';
import { demoFor } from '../../resources/js/Support/exerciseDemos.js';

const dest = process.argv[2];
if (!dest) throw new Error('Expected Android generated asset directory');
const files = readdirSync(resolve('public/images/exercises'));
const labels = {};
for (const file of files.filter(file => file.endsWith('.gif')).sort()) {
    const slug = file.slice(0, -4);
    if (!files.includes(slug + '.png')) throw new Error('Missing poster: ' + slug);
    const demo = demoFor(slug);
    if (demo?.label) labels[slug] = demo.label;
}
if (!labels['lateral-raise']) throw new Error('Lateral raise guidance missing');
mkdirSync(dest, { recursive: true });
writeFileSync(resolve(dest, 'exercise-guidance.json'), JSON.stringify(labels));
console.log('Exported ' + Object.keys(labels).length + ' exercise guidance entries.');

exportMuscleMap(dest);
