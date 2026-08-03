#!/usr/bin/env node
/* =============================================================================
 *  PRMS - Doi ten 7 entity cho khop ten bang trong CSDL   (ban 2)
 * -----------------------------------------------------------------------------
 *    Assignment    -> Allocation         (bang: allocation)
 *    Team          -> Department         (bang: department)
 *    StaffMember   -> Staff              (bang: staff)
 *    UserAccount   -> Account            (bang: account)
 *    ConflictCase  -> Conflict           (bang: conflict)
 *    Milestone     -> ProjectMilestone   (bang: project_milestone)
 *    Skillset      -> SkillSet           (bang: skill_set)
 *
 *  CACH DUNG - dung tai thu muc goc cua prms-backend:
 *      node doi_ten_entity.js --check     (xem truoc, KHONG sua gi)
 *      node doi_ten_entity.js             (sua that)
 *
 *  Sau khi sua:
 *      git diff --stat
 *      gradlew build -x test
 *      git checkout . & git reset      (neu muon huy toan bo)
 *
 *  KHONG dung toi CSDL. Ten bang giu nguyen, chi doi ten class Java.
 *
 * -----------------------------------------------------------------------------
 *  KHAC BAN 1 (ban 1 CO LOI, dung ban nay):
 *
 *  Ban 1 dung ky tu NUL lam ma giu cho. Ky tu do bien file thanh nhi phan, va
 *  khi tai qua mang thi bi mat, khien ma giu cho tro thanh "S0"/"S1" con bieu
 *  thuc khoi phuc tro thanh /S(\d+)/ - no khop luon "S256" trong
 *  SignatureAlgorithm.HS256 va thay bang undefined.
 *
 *  Ban 2 dung ma giu cho thuan chu (PRMSxSTRxN x), va them hai lop kiem tra:
 *     1. Truoc khi chay: bao loi neu ma nguon tinh co da chua chuoi giu cho.
 *     2. Sau moi file: kiem tra khoi phuc dung nguyen ven; con sot ma giu cho
 *        thi bao loi va KHONG ghi file.
 * ============================================================================= */
 
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
 
const RENAMES = [
  ['Assignment', 'Allocation'],
  ['Team', 'Department'],
  ['StaffMember', 'Staff'],
  ['UserAccount', 'Account'],
  ['ConflictCase', 'Conflict'],
  ['Milestone', 'ProjectMilestone'],
  ['Skillset', 'SkillSet'],
];
 
// Ma giu cho: thuan chu ASCII nen song sot qua moi duong truyen file.
const TAG = 'PRMSxSTRx';
const mark = (i) => TAG + i + 'x';
const MARK_RE = new RegExp(TAG + '(\\d+)x', 'g');
 
const ENTITY_DIR = path.join('src', 'main', 'java', 'com', 'g105', 'prms_backend', 'model', 'entity');
const CHECK_ONLY = process.argv.includes('--check');
 
/* --- Vung @Query( ... ): chuoi ben trong VAN phai doi vi JPQL dung ten class --- */
function findQuerySpans(src) {
  const spans = [];
  let i = 0;
  for (;;) {
    const at = src.indexOf('@Query(', i);
    if (at < 0) break;
    let j = at + '@Query'.length;
    let depth = 0, inStr = false, esc = false;
    for (; j < src.length; j++) {
      const c = src[j];
      if (inStr) {
        if (esc) esc = false;
        else if (c === '\\') esc = true;
        else if (c === '"') inStr = false;
      } else if (c === '"') inStr = true;
      else if (c === '(') depth++;
      else if (c === ')') { depth--; if (depth === 0) break; }
    }
    spans.push([at, j]);
    i = j + 1;
  }
  return spans;
}
 
const inSpans = (pos, spans) => spans.some(([a, b]) => pos >= a && pos <= b);
 
/* --- Che cac chuoi can bao ve; bo qua chuoi nam trong comment --- */
function protectStrings(src) {
  const spans = findQuerySpans(src);
  const kept = [];
  let out = '', i = 0;
 
  while (i < src.length) {
    const c = src[i];
 
    if (c === '/' && src[i + 1] === '/') {                  // comment mot dong
      const nl = src.indexOf('\n', i);
      const end = nl < 0 ? src.length : nl;
      out += src.slice(i, end); i = end; continue;
    }
    if (c === '/' && src[i + 1] === '*') {                  // comment nhieu dong
      const close = src.indexOf('*/', i + 2);
      const end = close < 0 ? src.length : close + 2;
      out += src.slice(i, end); i = end; continue;
    }
    if (c === "'") {                                        // char literal
      let j = i + 1, esc = false;
      for (; j < src.length; j++) {
        if (esc) { esc = false; continue; }
        if (src[j] === '\\') { esc = true; continue; }
        if (src[j] === "'") { j++; break; }
      }
      out += src.slice(i, j); i = j; continue;
    }
    if (c === '"') {                                        // chuoi
      const start = i;
      let j = i + 1, esc = false;
      for (; j < src.length; j++) {
        if (esc) { esc = false; continue; }
        if (src[j] === '\\') { esc = true; continue; }
        if (src[j] === '"') { j++; break; }
      }
      const lit = src.slice(start, j);
      if (inSpans(start, spans)) {
        out += lit;                                         // trong @Query -> cho doi
      } else {
        out += mark(kept.length);                           // ngoai @Query -> bao ve
        kept.push(lit);
      }
      i = j; continue;
    }
    out += c; i++;
  }
  return { text: out, kept };
}
 
const restoreStrings = (text, kept) =>
  text.replace(MARK_RE, (whole, n) => {
    const v = kept[Number(n)];
    if (v === undefined) throw new Error('Ma giu cho lac: ' + whole);
    return v;
  });
 
function convert(src, file) {
  if (src.includes(TAG)) {
    throw new Error(`File ${file} da chua chuoi "${TAG}". Doi hang so TAG trong script roi chay lai.`);
  }
  const { text, kept } = protectStrings(src);
 
  // Lop kiem tra 1: che roi khoi phuc ngay phai ra dung ban goc.
  if (restoreStrings(text, kept) !== src) {
    throw new Error(`File ${file}: che/khoi phuc chuoi khong khop ban goc. Da bo qua file nay.`);
  }
 
  let body = text;
  const counts = {};
  for (const [oldName, newName] of RENAMES) {
    const re = new RegExp(`\\b${oldName}\\b`, 'g');
    const n = (body.match(re) || []).length;
    if (n) { counts[oldName] = n; body = body.replace(re, newName); }
  }
  const out = restoreStrings(body, kept);
 
  // Lop kiem tra 2: khong duoc sot ma giu cho nao trong ket qua.
  if (out.includes(TAG)) {
    throw new Error(`File ${file}: con sot ma giu cho sau khi khoi phuc.`);
  }
  return { out, counts };
}
 
/* ---------------------------------------------------------------- main ---- */
 
if (!fs.existsSync('build.gradle.kts')) {
  console.error('Khong thay build.gradle.kts. Hay cd vao thu muc goc cua prms-backend.');
  process.exit(1);
}
if (!fs.existsSync(ENTITY_DIR)) {
  console.error('Khong thay thu muc entity: ' + ENTITY_DIR);
  process.exit(1);
}
 
if (!CHECK_ONLY) {
  let dirty = '';
  try { dirty = execFileSync('git', ['status', '--porcelain'], { encoding: 'utf8' }); }
  catch { console.error('Thu muc nay khong phai kho git.'); process.exit(1); }
  if (dirty.trim()) {
    console.error('Cay lam viec dang co thay doi chua commit:\n' + dirty);
    console.error('Hay commit hoac stash truoc, de con "git checkout ." quay lai duoc.');
    process.exit(1);
  }
  for (const [oldName, newName] of RENAMES) {
    if (oldName.toLowerCase() === newName.toLowerCase()) continue;
    if (fs.existsSync(path.join(ENTITY_DIR, newName + '.java'))) {
      console.error(`Da ton tai entity ${newName}.java. Dung lai de khong ghi de.`);
      process.exit(1);
    }
  }
}
 
function walk(dir, acc = []) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) walk(p, acc);
    else if (e.name.endsWith('.java')) acc.push(p);
  }
  return acc;
}
 
/* --- Chay thu toan bo TRUOC khi dong vao dau file nao --- */
const files = walk('src');
const planned = [];
const errors = [];
for (const f of files) {
  const src = fs.readFileSync(f, 'utf8');
  try {
    const { out, counts } = convert(src, f);
    if (out !== src) planned.push({ f, out, counts });
  } catch (e) {
    errors.push(e.message);
  }
}
if (errors.length) {
  console.error('== CO LOI, KHONG SUA GI CA ==');
  errors.forEach((e) => console.error('   ' + e));
  process.exit(1);
}
 
console.log(CHECK_ONLY ? '== XEM TRUOC (khong sua gi) ==' : '== Cac file se sua ==');
for (const p of planned) {
  const detail = Object.entries(p.counts).map(([k, v]) => `${k}:${v}`).join(' ');
  console.log(`   ${p.f}  (${detail})`);
}
 
const total = {};
for (const p of planned) {
  for (const k of Object.keys(p.counts)) total[k] = (total[k] || 0) + p.counts[k];
}
 
if (!CHECK_ONLY) {
  console.log('\n== Doi ten file entity ==');
  for (const [oldName, newName] of RENAMES) {
    const src = path.join(ENTITY_DIR, oldName + '.java');
    const dst = path.join(ENTITY_DIR, newName + '.java');
    if (!fs.existsSync(src)) { console.log(`   bo qua (khong thay) ${oldName}.java`); continue; }
    if (oldName.toLowerCase() === newName.toLowerCase()) {
      // Chi khac hoa/thuong: Windows coi hai ten la mot nen phai di vong qua ten tam.
      const tmp = path.join(ENTITY_DIR, newName + '__tmp.java');
      execFileSync('git', ['mv', src, tmp]);
      execFileSync('git', ['mv', tmp, dst]);
    } else {
      execFileSync('git', ['mv', src, dst]);
    }
    console.log(`   ${oldName}.java -> ${newName}.java`);
  }
 
  console.log('\n== Ghi noi dung ==');
  for (const p of planned) {
    // File entity vua doi ten -> ghi vao duong dan moi.
    let target = p.f;
    for (const [oldName, newName] of RENAMES) {
      const oldPath = path.join(ENTITY_DIR, oldName + '.java');
      if (p.f === oldPath) { target = path.join(ENTITY_DIR, newName + '.java'); break; }
    }
    fs.writeFileSync(target, p.out, 'utf8');
  }
  console.log(`   Da ghi ${planned.length} file.`);
}
 
console.log('\n== Ket qua ==');
for (const [oldName, newName] of RENAMES) {
  console.log(`   ${oldName.padEnd(13)} -> ${newName.padEnd(17)} : ${total[oldName] || 0} cho`);
}
console.log(`\n${CHECK_ONLY ? 'Se sua' : 'Da sua'} ${planned.length} file .java trong tong so ${files.length}`);
 
if (CHECK_ONLY) {
  console.log('\nChay lai khong co --check de sua that.');
} else {
  console.log('\nViec tiep theo:');
  console.log('   git diff --stat');
  console.log('   gradlew build -x test');
  console.log('\nMuon huy toan bo: git checkout . & git reset');
}