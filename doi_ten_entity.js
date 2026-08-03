#!/usr/bin/env node
/* =============================================================================
 *  PRMS - Doi ten 7 entity cho khop ten bang trong CSDL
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
 *      git checkout . ; git reset      (neu muon huy toan bo)
 *
 *  KHONG dung toi CSDL. Ten bang giu nguyen, chi doi ten class Java. Hibernate
 *  doc @Table(name=...) chu khong doc ten class, nen hanh vi chuong trinh khong
 *  doi. Day thuan tuy la viec de doc code.
 *
 * -----------------------------------------------------------------------------
 *  VI SAO KHONG THAY THE THANG BANG SEARCH & REPLACE
 *
 *  Thay tat ca "Team" thanh "Department" se pha hong nhung chuoi nhu:
 *      "Chua gan Team"            -> chu hien thi cho nguoi dung
 *      "Team khong ton tai: "     -> thong bao loi
 *      "tai khoan Team Lead"      -> chu hien thi cho nguoi dung
 *      "Team Alpha"               -> du lieu mau trong file Excel
 *  va lam lech du lieu da ghi trong bang audit_log:
 *      audit.log(..., "StaffMember", ...)   -> cac dong cu ghi "StaffMember",
 *                                              dong moi se ghi "Staff"
 *      .entityType("ConflictCase")          -> tuong tu
 *
 *  Nen script nay BAO VE moi chuoi "..." khoi bi sua, TRU chuoi nam trong
 *  @Query(...) - vi trong JPQL thi ten entity la ten class, bat buoc phai doi:
 *      @Query("SELECT s FROM StaffMember s ...")  ->  "... FROM Staff s ..."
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
 
const ENTITY_DIR = path.join('src', 'main', 'java', 'com', 'g105', 'prms_backend', 'model', 'entity');
const CHECK_ONLY = process.argv.includes('--check');
 
/* --------------------------------------------------------------------------
   Tim vi tri cac vung @Query( ... ) - chuoi ben trong day VAN phai doi.
   Quet thu cong thay vi dung regex vi @Query co the long nhieu dau ngoac va
   chua ca dau nhay trong chuoi.
   -------------------------------------------------------------------------- */
function findQuerySpans(src) {
  const spans = [];
  let i = 0;
  while (true) {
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
 
/* --------------------------------------------------------------------------
   Che cac chuoi CAN BAO VE bang ma giu cho, doi ten xong thi tra lai.
   Bo qua chuoi nam trong comment (dau " trong comment khong mo chuoi).
   -------------------------------------------------------------------------- */
function protectStrings(src) {
  const spans = findQuerySpans(src);
  const kept = [];
  let out = '';
  let i = 0;
 
  while (i < src.length) {
    const c = src[i];
 
    if (c === '/' && src[i + 1] === '/') {                 // comment mot dong
      const nl = src.indexOf('\n', i);
      const end = nl < 0 ? src.length : nl;
      out += src.slice(i, end); i = end; continue;
    }
    if (c === '/' && src[i + 1] === '*') {                 // comment nhieu dong
      const close = src.indexOf('*/', i + 2);
      const end = close < 0 ? src.length : close + 2;
      out += src.slice(i, end); i = end; continue;
    }
    if (c === "'") {                                       // char literal
      let j = i + 1, esc = false;
      for (; j < src.length; j++) {
        if (esc) { esc = false; continue; }
        if (src[j] === '\\') { esc = true; continue; }
        if (src[j] === "'") { j++; break; }
      }
      out += src.slice(i, j); i = j; continue;
    }
    if (c === '"') {                                       // chuoi
      const start = i;
      let j = i + 1, esc = false;
      for (; j < src.length; j++) {
        if (esc) { esc = false; continue; }
        if (src[j] === '\\') { esc = true; continue; }
        if (src[j] === '"') { j++; break; }
      }
      const lit = src.slice(start, j);
      if (inSpans(start, spans)) {
        out += lit;                                        // trong @Query -> cho doi
      } else {
        out += `S${kept.length}`;              // ngoai @Query -> bao ve
        kept.push(lit);
      }
      i = j; continue;
    }
    out += c; i++;
  }
  return { text: out, kept };
}
 
const restoreStrings = (text, kept) =>
  text.replace(/S(\d+)/g, (_, n) => kept[Number(n)]);
 
function convert(src) {
  const { text, kept } = protectStrings(src);
  let body = text;
  const counts = {};
  for (const [oldName, newName] of RENAMES) {
    const re = new RegExp(`\\b${oldName}\\b`, 'g');
    const n = (body.match(re) || []).length;
    if (n) { counts[oldName] = n; body = body.replace(re, newName); }
  }
  return { out: restoreStrings(body, kept), counts };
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
 
/* --- Buoc 1: doi ten file entity --- */
if (!CHECK_ONLY) {
  console.log('== Buoc 1: doi ten file entity ==');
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
  console.log('');
}
 
/* --- Buoc 2: doi dinh danh trong ma nguon --- */
function walk(dir, acc = []) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) walk(p, acc);
    else if (e.name.endsWith('.java')) acc.push(p);
  }
  return acc;
}
 
console.log(CHECK_ONLY ? '== XEM TRUOC (khong sua gi) ==' : '== Buoc 2: doi dinh danh trong ma nguon ==');
 
const files = walk('src');
const total = {};
let changed = 0;
 
for (const f of files) {
  const src = fs.readFileSync(f, 'utf8');
  const { out, counts } = convert(src);
  if (out === src) continue;
  changed++;
  for (const k of Object.keys(counts)) total[k] = (total[k] || 0) + counts[k];
  if (!CHECK_ONLY) fs.writeFileSync(f, out, 'utf8');
  const detail = Object.entries(counts).map(([k, v]) => `${k}:${v}`).join(' ');
  console.log(`   ${f}  (${detail})`);
}
 
console.log('\n== Ket qua ==');
for (const [oldName, newName] of RENAMES) {
  console.log(`   ${oldName.padEnd(13)} -> ${newName.padEnd(17)} : ${total[oldName] || 0} cho`);
}
console.log(`\n${CHECK_ONLY ? 'Se sua' : 'Da sua'} ${changed} file .java trong tong so ${files.length}`);
 
if (CHECK_ONLY) {
  console.log('\nChay lai khong co --check de sua that.');
} else {
  console.log('\nViec tiep theo:');
  console.log('   git diff --stat');
  console.log('   gradlew build -x test');
  console.log('\nMuon huy toan bo: git checkout . ; git reset');
}