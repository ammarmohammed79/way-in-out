/* Minimal ISO/IEC 18004 QR Code SVG Generator (Offline, Zero-Dependency, Versions 1-14, ECC Level L) */
(function (global) {
  'use strict';

  // GF(256) with primitive polynomial 0x11D
  const EXP = new Uint8Array(512);
  const LOG = new Uint8Array(256);
  let x = 1;
  for (let i = 0; i < 255; i++) {
    EXP[i] = x;
    LOG[x] = i;
    x <<= 1;
    if (x & 0x100) x ^= 0x11d;
  }
  for (let i = 255; i < 512; i++) EXP[i] = EXP[i - 255];

  function gfMul(a, b) {
    return (a === 0 || b === 0) ? 0 : EXP[LOG[a] + LOG[b]];
  }

  function rsGenerator(deg) {
    let poly = [1];
    for (let i = 0; i < deg; i++) {
      const next = new Array(poly.length + 1).fill(0);
      for (let j = 0; j < poly.length; j++) {
        next[j] ^= poly[j];
        next[j + 1] ^= gfMul(poly[j], EXP[i]);
      }
      poly = next;
    }
    return poly;
  }

  function rsEncode(data, ecLen) {
    const gen = rsGenerator(ecLen);
    const out = new Uint8Array(ecLen);
    for (let i = 0; i < data.length; i++) {
      const factor = data[i] ^ out[0];
      out.copyWithin(0, 1);
      out[ecLen - 1] = 0;
      if (factor !== 0) {
        for (let j = 0; j < ecLen; j++) {
          out[j] ^= gfMul(gen[j + 1], factor);
        }
      }
    }
    return out;
  }

  // Version specs for ECC Level L: [totalCodewords, ecPerBlock, numBlocksGroup1, dataPerBlockG1, numBlocksGroup2, dataPerBlockG2, alignmentCenters]
  const VERSIONS = {
    1:  [26,  7,  1, 19, 0, 0,  []],
    2:  [44,  10, 1, 34, 0, 0,  [6, 18]],
    3:  [70,  15, 1, 55, 0, 0,  [6, 22]],
    4:  [100, 20, 1, 80, 0, 0,  [6, 26]],
    5:  [134, 26, 1, 108, 0, 0, [6, 30]],
    6:  [172, 18, 2, 68, 0, 0,  [6, 34]],
    7:  [196, 20, 2, 78, 0, 0,  [6, 22, 38]],
    8:  [242, 24, 2, 97, 0, 0,  [6, 24, 42]],
    9:  [292, 30, 2, 116, 0, 0, [6, 26, 46]],
    10: [346, 18, 2, 68, 2, 69, [6, 28, 50]],
    11: [404, 20, 4, 81, 0, 0,  [6, 30, 54]],
    12: [466, 24, 2, 92, 2, 93, [6, 32, 58]],
    13: [532, 26, 4, 107, 0, 0, [6, 34, 62]],
    14: [581, 30, 3, 115, 1, 116, [6, 26, 46, 66]],
    15: [655, 22, 5, 87, 1, 88, [6, 26, 48, 70]],
    16: [733, 24, 5, 98, 1, 99, [6, 26, 50, 74]],
    17: [815, 28, 1, 107, 5, 108, [6, 30, 54, 78]],
    18: [901, 30, 5, 120, 1, 121, [6, 30, 56, 82]],
    19: [991, 28, 3, 113, 4, 114, [6, 30, 58, 86]],
    20: [1085, 28, 3, 107, 5, 108, [6, 34, 62, 90]]
  };

  function getFormatBits(mask) {
    // ECC L = 01
    const data = (1 << 3) | mask;
    let rem = data;
    for (let i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
    return ((data << 10) | rem) ^ 0x5412;
  }

  function getVersionBits(ver) {
    let rem = ver;
    for (let i = 0; i < 12; i++) rem = (rem << 1) ^ ((rem >>> 11) * 0x1f25);
    return (ver << 12) | rem;
  }

  function encodeQR(text) {
    const bytes = new TextEncoder().encode(text);
    let ver = 0;
    for (let v = 1; v <= 20; v++) {
      const s = VERSIONS[v];
      const dataCap = s[2] * s[3] + s[4] * s[5];
      const headerBits = 4 + (v <= 9 ? 8 : 16);
      if (Math.ceil((headerBits + bytes.length * 8) / 8) <= dataCap) {
        ver = v;
        break;
      }
    }
    if (!ver) return null;

    const spec = VERSIONS[ver];
    const [totalCw, ecPerBlock, g1Count, g1Data, g2Count, g2Data, align] = spec;
    const dataCap = g1Count * g1Data + g2Count * g2Data;

    // Build bit stream: Mode=0100 (Byte), Char count, Payload, Terminator, Pad
    const bits = [];
    function pushBits(val, len) {
      for (let i = len - 1; i >= 0; i--) bits.push((val >>> i) & 1);
    }
    pushBits(0b0100, 4);
    pushBits(bytes.length, ver <= 9 ? 8 : 16);
    for (let i = 0; i < bytes.length; i++) pushBits(bytes[i], 8);
    const maxBits = dataCap * 8;
    for (let i = 0; i < 4 && bits.length < maxBits; i++) bits.push(0);
    while (bits.length % 8 !== 0) bits.push(0);
    const dataCw = [];
    for (let i = 0; i < bits.length; i += 8) {
      let b = 0;
      for (let j = 0; j < 8; j++) b = (b << 1) | bits[i + j];
      dataCw.push(b);
    }
    const pads = [0xec, 0x11];
    let pIdx = 0;
    while (dataCw.length < dataCap) {
      dataCw.push(pads[pIdx]);
      pIdx ^= 1;
    }

    // Split into blocks & compute ECC
    const dataBlocks = [];
    const ecBlocks = [];
    let offset = 0;
    for (let i = 0; i < g1Count; i++) {
      const blk = dataCw.slice(offset, offset + g1Data);
      offset += g1Data;
      dataBlocks.push(blk);
      ecBlocks.push(rsEncode(blk, ecPerBlock));
    }
    for (let i = 0; i < g2Count; i++) {
      const blk = dataCw.slice(offset, offset + g2Data);
      offset += g2Data;
      dataBlocks.push(blk);
      ecBlocks.push(rsEncode(blk, ecPerBlock));
    }

    // Interleave data and EC codewords
    const finalCw = [];
    const maxDataLen = Math.max(g1Data, g2Data);
    for (let i = 0; i < maxDataLen; i++) {
      for (let b = 0; b < dataBlocks.length; b++) {
        if (i < dataBlocks[b].length) finalCw.push(dataBlocks[b][i]);
      }
    }
    for (let i = 0; i < ecPerBlock; i++) {
      for (let b = 0; b < ecBlocks.length; b++) {
        finalCw.push(ecBlocks[b][i]);
      }
    }

    const size = ver * 4 + 17;
    const mat = Array.from({ length: size }, () => new Int8Array(size).fill(-1));
    const isFunc = Array.from({ length: size }, () => new Uint8Array(size));

    function setFunc(r, c, val) {
      if (r >= 0 && r < size && c >= 0 && c < size) {
        mat[r][c] = val ? 1 : 0;
        isFunc[r][c] = 1;
      }
    }

    // Finder patterns + separators
    function drawFinder(r, c) {
      for (let dr = -1; dr <= 7; dr++) {
        for (let dc = -1; dc <= 7; dc++) {
          const rr = r + dr, cc = c + dc;
          if (rr < 0 || rr >= size || cc < 0 || cc >= size) continue;
          const inBox = dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6;
          const border = dr === 0 || dr === 6 || dc === 0 || dc === 6;
          const center = dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4;
          setFunc(rr, cc, inBox && (border || center));
        }
      }
    }
    drawFinder(0, 0);
    drawFinder(0, size - 7);
    drawFinder(size - 7, 0);

    // Timing patterns
    for (let i = 8; i < size - 8; i++) {
      setFunc(6, i, i % 2 === 0);
      setFunc(i, 6, i % 2 === 0);
    }

    // Alignment patterns
    for (let i = 0; i < align.length; i++) {
      for (let j = 0; j < align.length; j++) {
        const cr = align[i], cc = align[j];
        if ((cr === 6 && cc === 6) || (cr === 6 && cc === size - 7) || (cr === size - 7 && cc === 6)) continue;
        for (let dr = -2; dr <= 2; dr++) {
          for (let dc = -2; dc <= 2; dc++) {
            setFunc(cr + dr, cc + dc, Math.max(Math.abs(dr), Math.abs(dc)) !== 1);
          }
        }
      }
    }

    // Reserve format areas + dark module
    for (let i = 0; i <= 8; i++) {
      if (i !== 6) { setFunc(8, i, 0); setFunc(i, 8, 0); }
    }
    for (let i = size - 8; i < size; i++) {
      setFunc(8, i, 0);
      setFunc(i, 8, 0);
    }
    setFunc(size - 8, 8, 1);

    // Version info for v >= 7
    if (ver >= 7) {
      const vb = getVersionBits(ver);
      for (let i = 0; i < 18; i++) {
        const bit = (vb >>> i) & 1;
        const r = Math.floor(i / 3), c = size - 11 + (i % 3);
        setFunc(r, c, bit);
        setFunc(c, r, bit);
      }
    }

    // Place data bits in zigzag
    let bitIdx = 0;
    const totalBits = finalCw.length * 8;
    for (let right = size - 1; right >= 1; right -= 2) {
      if (right === 6) right = 5;
      for (let vert = 0; vert < size; vert++) {
        const upward = ((right + 1) & 2) === 0;
        const r = upward ? (size - 1 - vert) : vert;
        for (let j = 0; j < 2; j++) {
          const c = right - j;
          if (isFunc[r][c]) continue;
          let bit = 0;
          if (bitIdx < totalBits) {
            bit = (finalCw[bitIdx >>> 3] >>> (7 - (bitIdx & 7))) & 1;
            bitIdx++;
          }
          mat[r][c] = bit;
        }
      }
    }

    // Apply mask 0 ((r + c) % 2 === 0) — simple, fast, universally scannable
    const mask = 0;
    for (let r = 0; r < size; r++) {
      for (let c = 0; c < size; c++) {
        if (!isFunc[r][c] && ((r + c) % 2 === 0)) {
          mat[r][c] ^= 1;
        }
      }
    }

    // Write format info for mask 0
    const fb = getFormatBits(mask);
    for (let i = 0; i <= 5; i++) mat[8][i] = (fb >>> (14 - i)) & 1;
    mat[8][7] = (fb >>> 8) & 1;
    mat[8][8] = (fb >>> 7) & 1;
    mat[7][8] = (fb >>> 6) & 1;
    for (let i = 9; i < 15; i++) mat[14 - i][8] = (fb >>> (14 - i)) & 1;
    for (let i = 0; i < 8; i++) mat[8][size - 1 - i] = (fb >>> i) & 1;
    for (let i = 8; i < 15; i++) mat[size - 15 + i][8] = (fb >>> i) & 1;

    return { size, mat };
  }

  function toSVG(text, pixelSize) {
    const qr = encodeQR(text);
    if (!qr) return null;
    const quiet = 3;
    const dim = qr.size + quiet * 2;
    let d = '';
    for (let r = 0; r < qr.size; r++) {
      for (let c = 0; c < qr.size; c++) {
        if (qr.mat[r][c] === 1) {
          d += `M${c + quiet},${r + quiet}h1v1h-1z`;
        }
      }
    }
    const px = pixelSize || 220;
    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${dim} ${dim}" width="${px}" height="${px}" shape-rendering="crispEdges" role="img" aria-label="QR Code"><rect width="${dim}" height="${dim}" fill="#ffffff"/><path d="${d}" fill="#111111"/></svg>`;
  }

  global.WayInOutQR = { toSVG: toSVG };
})(window);
