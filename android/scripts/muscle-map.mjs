import { readFileSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';

// Export the original web paths, including the same neutral anatomical contours.
// The explicit template boundaries intentionally fail the build if the source
// structure changes, rather than silently emitting an incomplete body map.
export function parseMuscleFigure(source) {
    const between=(from,to,input=source)=>{
        const a=input.indexOf(from),b=input.indexOf(to,a+from.length);
        if(a<0||b<0)throw new Error('MuscleFigure boundary missing: '+from+' / '+to);
        return input.slice(a+from.length,b);
    };
    const silhouette=between('<!-- A continuous silhouette connects the shoulders, arms, pelvis and legs. -->','<g v-for="(transform, side) in sides"');
    const half=between('<g v-for="(transform, side) in sides" :key="side" :transform="transform">','</g>\n        <path v-if="!isFront"');
    const commonStart=half.split('<template v-if="isFront">')[0];
    const front=between('<template v-if="isFront">','</template>',half);
    const back=between('<template v-else>','</template>',half);
    const after=half.slice(half.lastIndexOf('</template>')+'</template>'.length);
    const contourStart=after.indexOf('<!-- Fine contours');
    if(contourStart<0)throw new Error('Muscle contour section missing');
    const commonEnd=after.slice(0,contourStart);
    const contours=after.slice(contourStart);
    const center=source.slice(source.lastIndexOf('</g>\n        <path v-if="!isFront"')+4,source.lastIndexOf('</svg>'));
    const paths=(input,view,defaultKind='line',contour=false)=>{
        const result=[];
        for(const match of input.matchAll(/<path\b([^>]*?)\/>/g)){
            const attrs=match[1];
            if(attrs.includes('v-if="isFront"')&&view!=='front')continue;
            if(attrs.includes('v-if="!isFront"')&&view!=='back')continue;
            if(/\bv-else\b/.test(attrs)){
                if(contour&&view!=='back')continue;
                if(!contour&&view!=='front')continue;
            }
            const attr=name=>attrs.match(new RegExp('(?:^|\\s)'+name+'="([^"]*)"'))?.[1];
            const d=attr('d');if(!d)throw new Error('Missing SVG path');
            const muscle=attrs.match(/v-bind="bind\('([^']+)'\)"/)?.[1]??'';
            const kind=muscle?'muscle':attrs.includes("muscleId('idle')")?'idle':attrs.includes('surfaceId')?'surface':defaultKind;
            result.push({d,muscle,kind,stroke:attr('stroke')??(contour?'#07101e':kind==='surface'?'#687c98':'#90a2b9'),opacity:Number(attr('stroke-opacity')??(contour ? .4 : kind==='surface' ? .45 : .3)),width:Number(attr('stroke-width')??(contour ? .65 : kind==='surface' ? .65 : .7))});
        }
        return result;
    };
    const data={};
    for(const view of ['front','back']){
        data[view]={base:paths(silhouette,view,'surface'),half:[...paths(commonStart,view),...paths(view==='front'?front:back,view),...paths(commonEnd,view),...paths(contours,view,'line',true)],center:paths(center,view)};
        if(data[view].base.length!==2||data[view].half.length<18||data[view].center.length!==1)throw new Error('Incomplete '+view+' anatomy');
    }
    const muscles=new Set(Object.values(data).flatMap(v=>v.half.map(p=>p.muscle)).filter(Boolean));
    const expected=['chest','shoulders','biceps','triceps','forearms','abs','obliques','upper_back','lats','lower_back','glutes','quads','hamstrings','calves'];
    if(expected.some(key=>!muscles.has(key)))throw new Error('Missing mapped muscle group');
    return data;
}

export function exportMuscleMap(dest) {
    const source=readFileSync(resolve('resources/js/Components/Dashboard/MuscleFigure.vue'),'utf8');
    const data=parseMuscleFigure(source);
    writeFileSync(resolve(dest,'muscle-map.json'),JSON.stringify(data));
    console.log('Exported front/back muscle map from web SVG ('+data.front.half.length+'/'+data.back.half.length+' half paths).');
}
