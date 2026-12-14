// Original 40 x 64 pixel designs. Run with node scripts/draw-capes.mjs.
// The game reads the cloth and wing textures separately. No image dependencies.
import { writeFileSync } from 'node:fs'
import { deflateSync, crc32 } from 'node:zlib'

const out = new URL('../src/client/resources/assets/clientcore/textures/cape/', import.meta.url)
const width = 40, height = 64
const pixels = new Uint32Array(width * height)
const color = hex => Number.parseInt(hex, 16)
function dot(x, y, c) {
  if (x >= 0 && x < width && y >= 0 && y < height)
    pixels[y * width + x] = typeof c === 'number' ? c : color(c)
}
function rect(x, y, w, h, c) {
  for (let j = y; j < y + h; j++) for (let i = x; i < x + w; i++) dot(i, j, c)
}
function bands(stops) {
  for (const [y, c] of stops) rect(0, y, width, height - y, c)
}
function line(c, ...points) {
  for (let a = 2; a < points.length; a += 2) {
    const x = points[a - 2], y = points[a - 1]
    const dx = points[a] - x, dy = points[a + 1] - y
    const n = Math.max(1, Math.abs(dx), Math.abs(dy))
    for (let i = 0; i <= n; i++) dot(x + Math.round(dx * i / n), y + Math.round(dy * i / n), c)
  }
}
function shape(c, ...points) {
  for (let y = 0; y < height; y++) {
    const xs = []
    for (let i = 0, j = points.length - 2; i < points.length; j = i, i += 2) {
      const a = points[i + 1], b = points[j + 1]
      if ((a > y) !== (b > y)) xs.push(points[i] + (y - a) * (points[j] - points[i]) / (b - a))
    }
    xs.sort((a,b) => a - b)
    for (let k = 0; k < xs.length; k += 2) {
      for (let x = Math.ceil(xs[k]); x <= xs[k+1]; x++) dot(x,y,c)
    }
  }
  line(c, ...points, points[0], points[1])
}
function disc(x, y, r, c) {
  for (let j = -r; j <= r; j++) {
    const n = Math.floor(Math.sqrt((r + 0.25) ** 2 - j*j))
    rect(x - n, y + j, 2 * n + 1, 1, c)
  }
}
function glint(x, y, c, r = 1) {
  rect(x - r, y, r * 2 + 1, 1, c)
  rect(x, y - r, 1, r * 2 + 1, c)
  dot(x, y, 'fffee5')
}
function specks(c, ...coords) {
  for (let i = 0; i < coords.length; i += 2) dot(coords[i],coords[i+1],c)
}
function pine(x, y, size, base, light) {
  rect(x, y, 1, size, base)
  for (let n = 1; n <= 5; n++) {
    const r = Math.max(1, Math.round(size * (n + 1) / 30))
    const b = y + Math.round(size * n / 5)
    const t = Math.max(y, b - r - 2)
    shape(base, x,t, x+r,b, x+1,b-1, x,b, x-r,b)
    line(light, x,t, x-r,b)
    if (r > 2) { dot(x-r+1,b-2,light); dot(x+2,b-2,light) }
  }
}

function storm() {
  bands([[0,'0e1233'],[9,'261e5b'],[16,'473285'],[25,'6647af'],[33,'9563d4'],[41,'d991f0']])
  for (const [x,y,r] of [[-1,21,9],[7,19,6],[14,14,7],[20,12,6],[35,14,9],[40,19,8]]) {
    disc(x,y,r,'8f69ec'); disc(x,y-2,r,'412d85')
  }
  for (const [x,y,r] of [[-1,11,11],[9,11,7],[16,8,6],[27,8,7],[36,11,8],[42,12,7]]) {
    disc(x,y,r,'6148ab'); disc(x-1,y-2,r,'231e56')
  }
  for (const [x,y,r] of [[1,1,11],[11,1,8],[23,-2,9],[35,1,9],[40,7,7]]) disc(x,y,r,'111335')
  line('9a7ce7',0,31,7,31,10,30,15,30); rect(28,27,8,1,'a07cf3')
  for (const [x,y] of [[5,17],[10,23],[13,13],[32,19],[38,27],[29,31],[4,31],[18,8],[30,6],[24,4]]) line('7672ca',x,y,x-2,y+4)
  // Bolts have a pale core and a stepped electric blue rim.
  shape('5254da',24,8,13,27,20,26,14,39,19,37,16,46,28,31,22,32,28,20,21,21)
  shape('83bbff',25,8,15,25,22,24,16,38,22,35,17,45,26,32,21,34,27,21,20,23)
  shape('ebffff',25,8,16,25,23,23,17,37,23,34,17,45,25,33,20,35,26,22,18,24)
  line('cdedff',21,15,27,17,32,23,35,24,39,31)
  line('8cb0fc',31,22,31,26,33,29); line('84c5ff',17,25,12,26,8,32,4,33,1,37)
  line('d2ffff',21,30,15,32,11,38)
  shape('352665',0,32,6,38,8,37,17,45,0,47)
  shape('302662',39,30,34,36,31,35,22,44,39,47)
  line('8368d4',39,31,34,37,32,36,24,43)
  bands([[45,'b080ec'],[46,'614db5'],[49,'413795'],[52,'282961'],[59,'16183a']])
  for (const [x,y,w] of [[13,45,12],[15,46,5],[17,47,6],[12,48,7],[15,50,10],[13,52,5],[18,53,3],[16,56,9],[20,58,4],[13,61,6]]) rect(x,y,w,1,y<49?'dcfaff':'927cee')
  for(const [x,y] of [[4,48],[9,54],[24,51],[27,48],[25,61],[7,58]]) rect(x,y,5,1,'6461be')
  shape('0f122e',0,35,4,40,7,41,9,46,13,47,0,48)
  shape('10102a',39,38,34,42,33,46,26,49,39,49)
  for (const [x,y,r] of [[1,59,7],[7,62,4],[37,58,6],[31,63,4]]) {
    disc(x,y,r,'403879'); disc(x,y+1,r,'090e22')
  }
}


function ember() {
  bands([[0,'110e22'],[12,'25112a'],[22,'46132d'],[31,'791833'],[41,'4c1226'],[54,'200f22']])
  disc(20,30,17,'5b172c'); disc(20,30,14,'921f2a')
  // Each wing is made of three swept primary feathers.
  for (const flip of [false,true]) {
    function feather(c, ...points) {
      shape(c, ...points.map((p,i)=> flip && !(i%2) ? 39-p : p))
    }
    feather('dc2b21',0,5,7,17,7,12,16,25,20,27,19,40,9,38,12,36,4,34,8,33,1,27,6,28,2,22)
    feather('ff5520',1,9,10,23,9,18,17,26,19,28,18,37,8,34,13,34,3,28,10,30,4,23)
    feather('ff9527',2,14,9,24,17,28,19,32,18,36,8,31,16,32,6,26,11,27,5,22)
    feather('ffde58',5,20,10,25,18,29,19,34,13,31,16,31,9,26)
    feather('fff6b0',9,25,14,28,19,30,19,32)
  }
  shape('dc3021',18,29,24,33,26,41,23,48,20,53,21,60,14,54,13,48,10,50,12,44,17,38)
  shape('ff6a1a',19,32,23,35,24,41,18,51,19,56,15,51,15,46,12,47,18,40)
  shape('ffbe31',19,31,23,34,22,41,17,48,17,51,16,47,19,40,16,42)
  shape('ffbf39',17,33,18,25,15,21,18,22,16,18,21,21,24,21,27,24,23,24,22,27,23,35)
  shape('fff8b6',18,31,20,25,18,22,23,22,25,23,22,23,21,28,22,33,20,40,17,44,19,37,17,34)
  dot(22,22,'6d1423')
  for (const [x,y] of [[6,6],[12,14],[25,12],[32,5],[34,39],[6,42],[29,49],[11,56],[26,58],[31,22],[16,8]]) {
    line('ea3e1a',x,y+1,x+1,y-2); dot(x,y,'ffd669')
  }
  glint(20,11,'ff994b'); glint(7,51,'f35e29'); glint(33,55,'f35e29')
  specks('ffc052',22,4,4,36,37,12,2,54,24,53,16,61,28,43,9,18,37,45,11,5)
}

function christmas() {
  bands([[0,'39122b'],[6,'61152d'],[13,'951e35'],[23,'b72736'],[37,'d83d3f'],[50,'f28463']])
  disc(20,16,13,'891932'); disc(20,16,10,'b62634'); disc(20,16,6,'e65139')
  for (const [x,y] of [[4,15],[11,7],[30,10],[35,24],[7,32],[32,36],[16,4]]) glint(x,y,'ffc583')
  specks('fff4cc',5,6,8,23,13,15,16,22,31,4,3,29,31,21,36,15,23,7,29,30,36,40,4,41,9,12,26,17)
  for(const [x,h] of [[0,18],[6,12],[10,14],[32,12],[38,21]]) pine(x,54-h,h,'7b243a','f47760')
  shape('ffded5',0,50,11,53,20,50,32,51,39,48,39,63,0,63)
  shape('d193ab',0,56,14,58,31,54,39,55,39,63,0,63)
  shape('fff2da',0,62,20,58,39,60,39,63,0,63)
  rect(18,44,5,12,'4f1827'); rect(18,48,2,7,'87352d')
  for(const [y,r] of [[32,15],[26,12],[20,9],[15,6]]) {
    const b=y+r+2
    shape('06283a',20,y,20+r,b,24,b-1,21,b+1,15,b-1,20-r,b)
    shape('08524c',20,y,20+r-2,b-2,23,b-3,21,b-1,16,b-3,21-r,b-1)
    shape('128566',20,y,22,y+6,19,y+6,17,b-4,23-r,b-3)
    line('adddd7',20-r,b,24-r,b-4,25-r,b-4,28-r,b-6)
    line('fff7db',20-r,b-1,23-r,b-4,25-r,b-5)
    line('bce5dc',20+r,b,17+r,b-3,15+r,b-3)
    for (let dx=3-r; dx<=r-3; dx++) dot(20+dx,b-3-Math.round(3*dx*dx/(r*r)),(dx%3===0)?'fff5aa':'efa338')
  }
  for(const [x,y] of [[20,25],[16,31],[24,34],[13,39],[19,41],[27,42],[22,49]]) {
    disc(x,y,1,'ff4151'); dot(x,y-1,'ffd49a')
  }
  for(const [x,y] of [[17,23],[22,30],[18,37],[24,39],[15,47],[25,46]]) glint(x,y,'ffb43c')
  shape('ffb221',20,8,21,13,26,13,22,16,24,20,20,17,16,20,18,16,14,13,19,13)
  glint(20,14,'fffbd4',3)
  for (const [x,y,c] of [[9,52,'a41b37'],[14,54,'df3040'],[25,52,'007566']]) {
    rect(x,y,6,5,c); rect(x+2,y,1,5,'ffe372'); rect(x,y+1,6,1,'ffbc44')
    dot(x+1,y-1,'ffd753'); dot(x+3,y-1,'ffd753')
  }
}


// Write RGBA PNGs with unfiltered rows, one logical texel per 4 x 4 square.
function word(n) {
  const b = Buffer.alloc(4)
  b.writeUInt32BE(n)
  return b
}
function chunk(type, data) {
  const body = Buffer.concat([Buffer.from(type), data])
  return Buffer.concat([word(data.length),body,word(crc32(body))])
}
function exportTexture(name, sample) {
  const w = 256, h = 128
  const rows = Buffer.alloc((w*4+1)*h)
  for (let y=0; y<h; y++) for (let x=0; x<w; x++) {
    const rgb = sample(x,y)
    if (rgb != null) rows.writeUInt32BE(rgb*256+255,y*(w*4+1)+1+x*4)
  }
  writeFileSync(new URL(name+'.png',out),Buffer.concat([
    Buffer.from('89504e470d0a1a0a','hex'),
    chunk('IHDR',Buffer.concat([word(w),word(h),Buffer.from([8,6,0,0,0])])),
    chunk('IDAT',deflateSync(rows,{level:9})),chunk('IEND',Buffer.alloc(0))
  ]))
}

function cloth(x,y) {
  // Front and back, a shaded lining, and four narrow seams.
  if (y<4) {
    if (x>=4 && x<44) return pixels[x-4]
    if (x>=44 && x<84) return pixels[63*40+x-44]
  } else if (y<68) {
    const row=(y-4)*40
    if (x<4) return pixels[row]
    if (x<44) return pixels[row+x-4]
    if (x<48) return pixels[row+39]
    if (x<88) return (pixels[row+87-x] & 0xfefefe) >>> 1
  }
}

// Bounds of the visible wing in the 64 x 32 player layout. Keep the motif
// centered and clip its edges as the wing narrows.
function wing(x,y) {
  const u=x>>2, v=y>>2
  if (v===0 && u>=31 && u<40 || v===1 && u>=32 && u<34 ||
      v>=11 && v<=21 && u===22) return pixels[0]
  if (v<2 || v>21) return
  const left=v<4?34:v<11?35:v<16?36:v<19?37:v<21?38:39
  const right=v<3?42:v<4?43:v<7?44:v<11?45:46
  if (u<left || u>=right) return
  const sx = Math.min(39, Math.max(0, x - 140))
  const sy = Math.min(63, Math.max(0, y - 16))
  return pixels[sy*40+sx]
}

for(const design of [storm,ember,christmas]) {
  design()
  exportTexture(design.name,cloth)
  exportTexture('elytra_'+design.name,wing)
}
