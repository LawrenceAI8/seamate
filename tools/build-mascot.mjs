// Draws the app's captain cat and writes the Android icon drawables. Usage: node tools/build-mascot.mjs [preview.html]
import fs from 'node:fs'

const FUR = '#FFF8EE', SHADE = '#D9CDBD', GINGER = '#F0934A', DARK = '#4A3F45', PINK = '#F59AA2', INK = '#2B1B14', WHITE = '#FFFFFF'
const CAP = '#FFFFFF', CAP_SHADE = '#D5E1E6', NAVY = '#1C2F4F', NAVY_LIGHT = '#35507C', GOLD = '#F2B73F', RED = '#D93B42', RED_DARK = '#A8262F', SEA = '#0F6E84'
const n = v => +v.toFixed(2)
const fill = (d, color) => ({ d, fill: color })
const line = (d, color, w) => ({ d, stroke: color, w })
const oval = (x, y, rx, ry = rx) => `M${n(x - rx)},${n(y)}A${rx},${ry} 0 1,0 ${n(x + rx)},${n(y)}A${rx},${ry} 0 1,0 ${n(x - rx)},${n(y)}Z`

const HEAD = 'M54,32C69,32 79,41 79,53C79,65 68,72 54,72C40,72 29,65 29,53C29,41 39,32 54,32Z'
const EAR_L = 'M29.6,51L21.6,26.4C20.9,23.8 23.4,21.9 25.8,23.1L45,33Z', EAR_R = 'M78.4,51L86.4,26.4C87.1,23.8 84.6,21.9 82.2,23.1L63,33Z'
const CROWN = 'M54,16C66,16 75.4,20 76,26C76.4,30.4 72.6,34.6 71,38.6H37C35.4,34.6 31.6,30.4 32,26C32.6,20 42,16 54,16Z'
const PEAK = 'M34.6,43.6Q54,38.6 73.4,43.6C74.6,46.6 73.4,49 71.4,49.4Q54,43.6 36.6,49.4C34.6,49 33.4,46.6 34.6,43.6Z'

const cat = [
  fill(EAR_L, GINGER), fill(EAR_R, DARK), fill('M30.2,43L25.6,28L38,35Z', PINK), fill('M77.8,43L82.4,28L70,35Z', PINK),
  fill(HEAD, FUR),
  // The two patches that make a calico.
  fill('M29,53C29,45 33.4,38.4 40.4,35L50,36C51,44 50.6,51 46.6,56C42,61.4 34,62.4 30.4,59.6C29.5,57.6 29,55.4 29,53Z', GINGER), fill('M79,53C79,45 74.6,38.4 67.6,35L61,36C59.6,42 60.6,48.6 64.4,52.6C68.6,57 75,58.6 78.4,57C78.8,55.8 79,54.4 79,53Z', DARK),
  fill(oval(49.3, 62.8, 6.6, 5.4), FUR), fill(oval(58.7, 62.8, 6.6, 5.4), FUR),
  fill(oval(37.6, 63, 3, 1.9), '#8CF59AA2'), fill(oval(70.4, 63, 3, 1.9), '#8CF59AA2'),
  ...[43.6, 64.4].flatMap(x => [fill(oval(x, 55.8, 4.7, 5.5), FUR), fill(oval(x, 55.8, 3.9, 4.7), INK), fill(oval(x + 1.3, 54, 1.5), WHITE), fill(oval(x - 1.2, 57.9, 0.8), WHITE)]),
  fill('M50.6,62.8Q54,64.2 57.4,62.8Q57,67.4 54,67.4Q51,67.4 50.6,62.8Z', '#A63D40'), line('M54,60.8V62.6M54,62.6Q51,65.2 48,62.8M54,62.6Q57,65.2 60,62.8', INK, 1.2),
  fill('M51.4,58.4Q54,57.4 56.6,58.4Q56.2,61 54,61.4Q51.8,61 51.4,58.4Z', PINK),
]
const cap = [
  fill(CROWN, CAP), line('M35.6,30.6Q43,35 54,35Q65,35 72.4,30.6', CAP_SHADE, 1.8),
  fill('M35,35.6Q54,31.4 73,35.6L73.8,44.4Q54,39.6 34.2,44.4Z', NAVY), fill(PEAK, '#101C31'), line('M39,45Q54,41.4 69,45', NAVY_LIGHT, 1.2), line('M36.6,42.8Q54,38.4 71.4,42.8', GOLD, 1.7),
  // The badge: an anchor.
  fill(oval(54, 31.4, 8.4, 8.2), GOLD), line('M54,28.4V36.2M50.8,29.8H57.2M49.4,32.8Q50,36.2 54,36.4Q58,36.2 58.6,32.8', NAVY, 1.7), line(oval(54, 27, 1.4), NAVY, 1.3),
]
const coat = [
  fill('M22,112C22,88 32,71 54,71C76,71 86,88 86,112Z', NAVY), fill('M44,70L54,86L64,70Q54,74 44,70Z', FUR), fill('M50.6,76H57.4L59,92L54,97L49,92Z', RED), fill('M43,69L54,87L47,95L36,74Z', NAVY_LIGHT), fill('M65,69L54,87L61,95L72,74Z', NAVY_LIGHT),
]
// The life ring the cat leans on. Its lower part is outside the round icon.
const ring = [
  { d: oval(54, 116, 37) + oval(54, 116, 19), fill: WHITE, evenOdd: true },
  ...[-52, 0, 52].map(a => { const p = (r, t) => { const q = (t - 90) * Math.PI / 180; return `${n(54 + r * Math.cos(q))},${n(116 + r * Math.sin(q))}` }; return fill(`M${p(37, a - 15)}A37,37 0 0,1 ${p(37, a + 15)}L${p(19, a + 15)}A19,19 0 0,0 ${p(19, a - 15)}Z`, RED) }),
  line('M26.6,97.4A33,33 0 0,1 38,86.8M70,86.8A33,33 0 0,1 81.4,97.4', CAP_SHADE, 1.2),
]
const paws = [36.5, 71.5].flatMap((x, i) => [fill(oval(x, 84, 6.4, 5.2), i ? FUR : GINGER), fill(oval(x, 85.2, 5.2, 3.8), FUR), line(`M${n(x - 1.8)},85.6V88.2M${n(x + 1.8)},85.6V88.2`, SHADE, 1)])
const waves = [line('M8,70Q13,66 18,70T28,70M80,70Q85,66 90,70T100,70M2,82Q7,78 12,82T22,82M86,82Q91,78 96,82T106,82', '#59FFFFFF', 2.4)]

const icon = [...waves, ...coat, ...cat, ...cap, ...ring, ...paws]

// One colour, for Android's themed icons: the face, the cap's band and the anchor are cut out.
const mono = [
  fill('M28.4,47L21.6,26.4C20.9,23.8 23.4,21.9 25.8,23.1L31,25.8Q31,31 33.6,35.6Q29.4,41 28.4,47Z', WHITE), fill('M79.6,47L86.4,26.4C87.1,23.8 84.6,21.9 82.2,23.1L77,25.8Q77,31 74.4,35.6Q78.6,41 79.6,47Z', WHITE),
  { d: 'M54,16C66,16 74.4,20 75,26C75.4,30.4 72.6,34 71.4,37.6Q54,32.6 36.6,37.6C35.4,34 32.6,30.4 33,26C33.6,20 42,16 54,16Z' + oval(54, 26, 4.6), fill: WHITE, evenOdd: true },
  { d: 'M34,41.4Q54,36.4 74,41.4C77.4,44.4 79,48.6 79,53C79,65 68,72 54,72C40,72 29,65 29,53C29,48.6 30.6,44.4 34,41.4Z' + oval(43.6, 54.6, 3.8, 4.6) + oval(64.4, 54.6, 3.8, 4.6) + 'M50.8,61H57.2L54,64.4Z', fill: WHITE, evenOdd: true },
  { d: oval(54, 116, 38) + oval(54, 116, 19) + oval(54, 116, 0.1), fill: WHITE, evenOdd: true },
]

export const out = {
  ic_launcher_front: { s: icon, scale: 0.8, move: [10.8, 10.4] },
  ic_launcher_mono: { s: mono, scale: 0.8, move: [10.8, 10.4] },
}
const attrs = s => s.fill ? `android:fillColor="${s.fill}"${s.evenOdd ? ' android:fillType="evenOdd"' : ''}` : `android:strokeColor="${s.stroke}" android:strokeWidth="${s.w}" android:strokeLineCap="round" android:strokeLineJoin="round"`
for (const [name, { s, scale, move }] of Object.entries(out)) fs.writeFileSync(new URL(`../app/src/main/res/drawable/${name}.xml`, import.meta.url), `<!-- Generated by tools/build-mascot.mjs -->
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <group android:scaleX="${scale}" android:scaleY="${scale}" android:translateX="${move[0]}" android:translateY="${move[1]}">
${s.map(p => `        <path ${attrs(p)} android:pathData="${p.d}" />`).join('\n')}
    </group>
</vector>
`)

// The map pin that shows where the user is: the app icon itself, as a round launcher shows it. The tip is at the bottom centre.
const PIN = 'M48,117C44,108 36,99 24,88C11,76 4,62 4,46A44,44 0 0,1 92,46C92,62 85,76 72,88C60,99 52,108 48,117Z', HOLE = oval(48, 46, 36.5)
// A launcher shows the middle 72 of the icon's 108 units.
const fit = 73 / 72, { s: face, scale: iconScale, move: iconMove } = out.ic_launcher_front
fs.writeFileSync(new URL('../app/src/main/res/drawable/me_pin.xml', import.meta.url), `<!-- Generated by tools/build-mascot.mjs -->
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="60dp" android:height="75dp" android:viewportWidth="96" android:viewportHeight="120">
    <path android:fillColor="${GOLD}" android:strokeColor="${INK}" android:strokeWidth="2.4" android:strokeLineJoin="round" android:pathData="${PIN}" />
    <path android:fillColor="${SEA}" android:pathData="${HOLE}" />
    <group>
        <clip-path android:pathData="${HOLE}" />
        <group android:scaleX="${n(iconScale * fit)}" android:scaleY="${n(iconScale * fit)}" android:translateX="${n(48 + (iconMove[0] - 54) * fit)}" android:translateY="${n(46 + (iconMove[1] - 54) * fit)}">
${face.map(p => `            <path ${attrs(p)} android:pathData="${p.d}" />`).join('\n')}
        </group>
    </group>
</vector>
`)
if (process.argv[2]) {
  const web = c => c.length === 9 ? '#' + c.slice(3) + c.slice(1, 3) : c
  const svg = ({ s, scale, move }, size, tint) => `<svg width="${size}" height="${size}" viewBox="18 18 72 72"><g transform="translate(${move}) scale(${scale})">${s.map(p => p.fill ? `<path d="${p.d}" fill="${tint ?? web(p.fill)}"${p.evenOdd ? ' fill-rule="evenodd"' : ''}/>` : `<path d="${p.d}" fill="none" stroke="${web(p.stroke)}" stroke-width="${p.w}" stroke-linecap="round" stroke-linejoin="round"/>`).join('')}</g></svg>`
  const mask = (art, z, r, bg, tint) => `<span style="display:inline-block;width:${z}px;height:${z}px;border-radius:${r};overflow:hidden;background:${bg};margin:8px">${svg(art, z, tint)}</span>`
  fs.writeFileSync(process.argv[2], `<body style="margin:0;background:#8B9A96">${[[330, '50%'], [230, '27%'], [96, '50%'], [48, '50%']].map(([z, r]) => mask(out.ic_launcher_front, z, r, SEA)).join('')}${mask(out.ic_launcher_mono, 150, '50%', '#2A2F3A', '#DCE6FF')}${mask(out.ic_launcher_mono, 48, '50%', '#2A2F3A', '#DCE6FF')}`)
}
