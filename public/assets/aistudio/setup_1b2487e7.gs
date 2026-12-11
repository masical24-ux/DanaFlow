/**
 * DANAFLOW - Google Sheets Setup + Apps Script Web App API
 * Kompatibel dengan GoogleSheetsClient.kt pada proyek DanaFlow.
 *
 * CARA PAKAI:
 * 1) Buat Google Spreadsheet baru.
 * 2) Extensions/Ekstensi > Apps Script.
 * 3) Ganti isi Code.gs dengan seluruh file ini, lalu Save.
 * 4) Jalankan fungsi setupDanaFlow() sekali dari editor dan beri izin.
 * 5) Deploy > New deployment > Web app; Execute as: Me.
 *    Untuk protokol aplikasi saat ini, akses perlu Anyone. Lihat catatan keamanan.
 */

const DF = Object.freeze({
  DEFAULT_SHEET: 'Transaksi',
  BOT_SHEET: 'BotWA',
  HEADERS: ['ID', 'Tanggal', 'Jenis', 'Kategori', 'Keterangan', 'Nominal', 'Metode Pembayaran', 'Catatan', 'Diperbarui'],
  BOT_HEADERS: ['ID', 'Pengirim', 'Perintah', 'Diterima', 'Status'],
  COLORS: { navy: '#123047', teal: '#0F766E', pale: '#E8F3F5', green: '#15803D', gray: '#64748B' }
});

/** Jalankan sekali untuk membuat struktur awal dan format spreadsheet. */
function setupDanaFlow() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  if (!ss) throw new Error('Buka Apps Script dari spreadsheet DanaFlow terlebih dahulu.');

  const tx = ensureSheet_(ss, DF.DEFAULT_SHEET, DF.HEADERS, DF.COLORS.navy);
  const bot = ensureSheet_(ss, DF.BOT_SHEET, DF.BOT_HEADERS, DF.COLORS.teal);
  formatTransactionSheet_(tx);
  formatBotSheet_(bot);
  createOptionalSheets_(ss);
  ss.setSpreadsheetTimeZone('Asia/Jakarta');
  ss.toast('Struktur DanaFlow berhasil disiapkan.', 'DanaFlow', 5);
  return { status: 'ok', spreadsheetId: ss.getId(), spreadsheetUrl: ss.getUrl(), sheets: ss.getSheets().map(s => s.getName()) };
}

/** Menu praktis saat spreadsheet dibuka. */
function onOpen() {
  SpreadsheetApp.getUi().createMenu('DanaFlow')
    .addItem('Setup / Perbaiki Struktur', 'setupDanaFlow')
    .addItem('Format Ulang Transaksi', 'formatDanaFlow')
    .addSeparator()
    .addItem('Info Koneksi', 'showConnectionInfo')
    .addToUi();
}

function formatDanaFlow() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  formatTransactionSheet_(ensureSheet_(ss, DF.DEFAULT_SHEET, DF.HEADERS, DF.COLORS.navy));
  formatBotSheet_(ensureSheet_(ss, DF.BOT_SHEET, DF.BOT_HEADERS, DF.COLORS.teal));
  ss.toast('Format DanaFlow diperbarui.', 'DanaFlow', 4);
}

function showConnectionInfo() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  SpreadsheetApp.getUi().alert('DanaFlow siap digunakan.\n\nSpreadsheet ID:\n' + ss.getId() + '\n\nURL:\n' + ss.getUrl() + '\n\nSetelah deploy Web App, masukkan URL /exec di Pengaturan DanaFlow.');
}

function ensureSheet_(ss, name, headers, color) {
  let sh = ss.getSheetByName(name);
  if (!sh) sh = ss.insertSheet(name);
  if (sh.getLastRow() === 0) sh.getRange(1, 1, 1, headers.length).setValues([headers]);
  else {
    const current = sh.getRange(1, 1, 1, headers.length).getDisplayValues()[0];
    // Jangan menimpa header yang sudah ada. Laporkan mismatch agar data lama aman.
    const mismatch = headers.some((h, i) => String(current[i] || '').trim() !== h);
    if (mismatch) throw new Error('Header sheet "' + name + '" tidak sesuai. Backup data lalu pastikan baris 1: ' + headers.join(' | '));
  }
  sh.setFrozenRows(1);
  sh.getRange(1, 1, 1, headers.length)
    .setFontWeight('bold').setFontColor('#FFFFFF').setBackground(color)
    .setHorizontalAlignment('center').setVerticalAlignment('middle');
  sh.setRowHeight(1, 34);
  return sh;
}

function formatTransactionSheet_(sh) {
  const widths = [190, 115, 115, 150, 260, 140, 160, 240, 170];
  widths.forEach((w, i) => sh.setColumnWidth(i + 1, w));
  sh.getRange('F:F').setNumberFormat('"Rp" #,##0;[Red]("Rp" #,##0)');
  sh.getRange('B:B').setNumberFormat('@');
  sh.getRange('I:I').setNumberFormat('@');
  sh.getRange(1, 1, Math.max(sh.getMaxRows(), 2), DF.HEADERS.length).setVerticalAlignment('middle');
  if (!sh.getFilter()) sh.getRange(1, 1, Math.max(sh.getLastRow(), 1), DF.HEADERS.length).createFilter();
}

function formatBotSheet_(sh) {
  [190, 170, 360, 180, 120].forEach((w, i) => sh.setColumnWidth(i + 1, w));
  sh.getRange('C:C').setWrap(true);
  sh.getRange('D:D').setNumberFormat('@');
  if (!sh.getFilter()) sh.getRange(1, 1, Math.max(sh.getLastRow(), 1), DF.BOT_HEADERS.length).createFilter();
}

/** Tab tambahan hanya template pengembangan; aplikasi Android saat ini belum menggunakannya. */
function createOptionalSheets_(ss) {
  const templates = {
    'Ringkasan': [['Indikator', 'Nilai'], ['Total Pemasukan', '=SUMIF(Transaksi!C:C,"Pemasukan",Transaksi!F:F)+SUMIF(Transaksi!C:C,"INCOME",Transaksi!F:F)'], ['Total Pengeluaran', '=SUMIF(Transaksi!C:C,"Pengeluaran",Transaksi!F:F)+SUMIF(Transaksi!C:C,"EXPENSE",Transaksi!F:F)'], ['Arus Kas Bersih', '=B2-B3']],
    'Anggaran': [['ID', 'Bulan', 'Kategori', 'Batas Anggaran', 'Realisasi', 'Sisa', 'Catatan']],
    'Dompet': [['ID Dompet', 'Nama Dompet', 'Jenis', 'Saldo Awal', 'Saldo Saat Ini', 'Aktif', 'Catatan']],
    'TargetTabungan': [['ID', 'Nama Target', 'Target Nominal', 'Terkumpul', 'Tenggat', 'Status', 'Catatan']],
    'Kategori': [['ID Kategori', 'Nama Kategori', 'Jenis', 'Ikon', 'Warna', 'Aktif']],
    'AuditLog': [['Waktu', 'Aktor', 'Aksi', 'ID Data', 'Keterangan']]
  };
  Object.keys(templates).forEach(name => {
    let sh = ss.getSheetByName(name);
    if (!sh) sh = ss.insertSheet(name);
    if (sh.getLastRow() === 0) sh.getRange(1, 1, templates[name].length, templates[name][0].length).setValues(templates[name]);
    sh.setFrozenRows(1);
    sh.getRange(1, 1, 1, sh.getLastColumn()).setFontWeight('bold').setFontColor('#FFFFFF').setBackground(DF.COLORS.gray);
    sh.autoResizeColumns(1, sh.getLastColumn());
  });
}

function openSpreadsheet_(id) {
  const clean = String(id || '').trim();
  return clean ? SpreadsheetApp.openById(clean) : SpreadsheetApp.getActiveSpreadsheet();
}

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

function getTransactionSheet_(ss, name) {
  return ensureSheet_(ss, String(name || DF.DEFAULT_SHEET).trim() || DF.DEFAULT_SHEET, DF.HEADERS, DF.COLORS.navy);
}

/** GET: read transaksi atau ambil antrean BotWA. */
function doGet(e) {
  try {
    const p = (e && e.parameter) || {};
    const ss = openSpreadsheet_(p.spreadsheetId);
    if (String(p.action || 'read').toLowerCase() === 'bot_list') {
      const sh = ensureSheet_(ss, DF.BOT_SHEET, DF.BOT_HEADERS, DF.COLORS.teal);
      const values = sh.getDataRange().getValues();
      const pending = [];
      for (let i = 1; i < values.length; i++) {
        const r = values[i];
        const status = String(r[4] || 'PENDING').toUpperCase();
        const command = String(r[2] || '').trim();
        if (command && status === 'PENDING') pending.push({ id: String(r[0] || ('bot_' + i)), sender: String(r[1] || ''), command: command, receivedAt: String(r[3] || '') });
      }
      return json_({ status: 'ok', count: pending.length, data: pending });
    }
    const sh = getTransactionSheet_(ss, p.sheetName);
    const values = sh.getDataRange().getValues();
    const data = [];
    for (let i = 1; i < values.length; i++) {
      const r = values[i];
      if (!r[0] && !r[4]) continue;
      data.push({ id: String(r[0] || ''), tanggal: display_(r[1]), jenis: String(r[2] || ''), kategori: String(r[3] || ''), keterangan: String(r[4] || ''), nominal: Number(r[5] || 0), metodePembayaran: String(r[6] || 'Cash'), catatan: String(r[7] || ''), diperbarui: display_(r[8]) });
    }
    return json_({ status: 'ok', spreadsheetTitle: ss.getName(), sheetName: sh.getName(), count: data.length, data: data });
  } catch (err) {
    return json_({ status: 'error', message: String(err && err.message || err) });
  }
}

/** POST: ping, upsert, delete, syncAll, bot_enqueue, bot_mark_done. */
function doPost(e) {
  const lock = LockService.getScriptLock();
  try {
    if (!e || !e.postData || !e.postData.contents) return json_({ status: 'error', message: 'Body request kosong.' });
    const body = JSON.parse(e.postData.contents);
    const action = String(body.action || 'upsert');
    const ss = openSpreadsheet_(body.spreadsheetId);

    if (action === 'bot_enqueue') {
      const sh = ensureSheet_(ss, DF.BOT_SHEET, DF.BOT_HEADERS, DF.COLORS.teal);
      const command = String(body.command || body.message || body.text || '').trim();
      if (!command) return json_({ status: 'error', message: 'Perintah WhatsApp kosong.' });
      const id = String(body.id || Utilities.getUuid());
      lock.waitLock(15000);
      try { sh.appendRow([id, String(body.sender || body.from || 'WhatsApp'), command, new Date().toISOString(), 'PENDING']); }
      finally { lock.releaseLock(); }
      return json_({ status: 'ok', id: id, message: 'Perintah masuk antrean DanaFlow.' });
    }

    if (action === 'bot_mark_done') {
      if (!body.commandId) return json_({ status: 'error', message: 'commandId wajib diisi.' });
      const sh = ensureSheet_(ss, DF.BOT_SHEET, DF.BOT_HEADERS, DF.COLORS.teal);
      const values = sh.getDataRange().getValues();
      for (let i = 1; i < values.length; i++) if (String(values[i][0]) === String(body.commandId)) { sh.getRange(i + 1, 5).setValue('DONE'); return json_({ status: 'ok', message: 'Perintah ditandai selesai.' }); }
      return json_({ status: 'error', message: 'Perintah tidak ditemukan.' });
    }

    const sh = getTransactionSheet_(ss, body.sheetName);
    if (action === 'ping') return json_({ status: 'ok', spreadsheetTitle: ss.getName(), rowCount: Math.max(0, sh.getLastRow() - 1) });

    lock.waitLock(20000);
    try {
      if (action === 'upsert') {
        if (!body.transaction || !body.transaction.id) throw new Error('transaction.id wajib diisi.');
        upsertTransaction_(sh, body.transaction);
      } else if (action === 'delete') {
        if (!body.transactionId) throw new Error('transactionId wajib diisi.');
        deleteTransaction_(sh, body.transactionId);
      } else if (action === 'syncAll') {
        if (!Array.isArray(body.transactions)) throw new Error('transactions harus berupa array.');
        const rows = body.transactions.map(toRow_);
        const oldRows = Math.max(0, sh.getLastRow() - 1);
        if (oldRows) sh.getRange(2, 1, oldRows, DF.HEADERS.length).clearContent();
        if (rows.length) sh.getRange(2, 1, rows.length, DF.HEADERS.length).setValues(rows);
      } else {
        throw new Error('Action tidak dikenal: ' + action);
      }
    } finally { lock.releaseLock(); }
    return json_({ status: 'ok', message: 'Sinkronisasi berhasil.' });
  } catch (err) {
    try { if (lock.hasLock()) lock.releaseLock(); } catch (_) {}
    return json_({ status: 'error', message: String(err && err.message || err) });
  }
}

function toRow_(t) {
  const amount = Number(t.nominal || 0);
  if (!isFinite(amount) || amount < 0) throw new Error('Nominal transaksi tidak valid.');
  return [String(t.id || ''), String(t.tanggal || ''), String(t.jenis || ''), String(t.kategori || ''), String(t.keterangan || ''), amount, String(t.metodePembayaran || 'Cash'), String(t.catatan || ''), String(t.diperbarui || new Date().toISOString())];
}

function upsertTransaction_(sh, t) {
  const row = toRow_(t);
  if (!row[0]) throw new Error('ID transaksi kosong.');
  const last = sh.getLastRow();
  if (last > 1) {
    const ids = sh.getRange(2, 1, last - 1, 1).getDisplayValues();
    for (let i = 0; i < ids.length; i++) if (ids[i][0] === row[0]) { sh.getRange(i + 2, 1, 1, DF.HEADERS.length).setValues([row]); return; }
  }
  sh.appendRow(row);
}

function deleteTransaction_(sh, id) {
  const last = sh.getLastRow();
  if (last < 2) return;
  const ids = sh.getRange(2, 1, last - 1, 1).getDisplayValues();
  for (let i = ids.length - 1; i >= 0; i--) if (ids[i][0] === String(id)) sh.deleteRow(i + 2);
}

function display_(value) {
  if (value instanceof Date) return Utilities.formatDate(value, Session.getScriptTimeZone() || 'Asia/Jakarta', 'yyyy-MM-dd HH:mm:ss');
  return String(value == null ? '' : value);
}
