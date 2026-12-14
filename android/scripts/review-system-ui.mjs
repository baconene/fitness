import {readdirSync,readFileSync} from 'node:fs';
import {resolve} from 'node:path';
const root=resolve('android/app/src/main/java/com/baconologies/fitbakes');
const files=readdirSync(root).filter(f=>f.endsWith('.kt'));
const failures=[];
const expected=['MainActivity.kt','SystemFrame.kt','SystemMotion.kt','SystemDialog.kt','SystemWorld.kt','QuestHub.kt','TrainingJournal.kt','LiveTrainingHud.kt','WalkingScreen.kt','RpgCollections.kt','TrainingGuide.kt'];
for(const name of expected)if(!files.includes(name))failures.push('Missing UI file '+name);
for(const name of files){
  const source=readFileSync(resolve(root,name),'utf8');
  if(/\b(?:AlertDialog|Card|ElevatedCard|OutlinedCard)\s*\(/.test(source))failures.push(name+': unapproved default Material card/dialog');
  if(!['SystemMotion.kt','LiveTrainingHud.kt'].includes(name)&&/\b(?:Button|OutlinedButton|ElevatedButton|FilledTonalButton)\s*\(/.test(source))failures.push(name+': primary control bypasses SystemAction');
  if(name!=='SystemMotion.kt'&&/\bTextButton\s*\(/.test(source))failures.push(name+': unapproved text action bypasses minimum touch target');
  if(name==='MainActivity.kt'&&(!source.includes('FitbakesTheme {')||/LARAVEL CONNECTED|Text\("Refresh"\)/.test(source)))failures.push(name+': theme or forbidden integration label');
  if(name==='WalkingScreen.kt'&&(!source.includes('SystemPanel(cyan,true)')||!source.includes('SystemAction("Finish walk"')))failures.push(name+': missing movement system frame or finish control');
}
if(failures.length){console.error(failures.join('\n'));process.exit(1)}
console.log('System UI source gate passed: '+files.length+' Kotlin files. This is not screenshot or animation verification.');
