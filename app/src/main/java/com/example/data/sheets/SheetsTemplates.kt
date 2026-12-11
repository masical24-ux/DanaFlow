package com.example.data.sheets

object SheetsTemplates {

    val spreadsheetColumns = listOf(
        "ID",
        "Tanggal",
        "Jenis",
        "Kategori",
        "Keterangan",
        "Nominal",
        "Metode Pembayaran",
        "Catatan",
        "Diperbarui"
    )

    val csvHeaderRow: String = spreadsheetColumns.joinToString(",")

    val appsScriptCode: String = """
/**
 * DANAFLOW - Google Sheets Setup + Apps Script Web App API (Lengkap)
 * Kompatibel penuh dengan aplikasi DanaFlow (Transaksi, Dompet, Tabungan, Tagihan, Transfer, TutupBuku, Kategori, BotWA, AuditLog & Ringkasan).
 *
 * CARA PAKAI:
 * 1) Buat atau buka Google Spreadsheet Anda.
 * 2) Ekstensi (Extensions) > Apps Script.
 * 3) Ganti isi file setup.gs / Code.gs dengan seluruh skrip ini lalu Simpan.
 * 4) Jalankan fungsi setupDanaFlow() sekali dari editor dan beri izin akses.
 * 5) Terapkan (Deploy) > Deployment Baru > Web app; Execute as: Me; Who has access: Anyone.
 * 6) Tempel URL /exec Web App dan URL Spreadsheet di menu Pengaturan DanaFlow.
 */

const DF = Object.freeze({
  DEFAULT_SHEET: 'Transaksi',
  BOT_SHEET: 'BotWA',
  WALLET_SHEET: 'Dompet',
  SAVINGS_SHEET: 'TargetTabungan',
  SAVINGS_ENTRY_SHEET: 'RiwayatTabungan',
  RECURRING_SHEET: 'Tagihan',
  TRANSFER_SHEET: 'TransferDompet',
  CLOSURE_SHEET: 'TutupBuku',
  CATEGORY_SHEET: 'Kategori',
  AUDIT_SHEET: 'AuditLog',
  HEADERS: ['ID', 'Tanggal', 'Jenis', 'Kategori', 'Keterangan', 'Nominal', 'Metode Pembayaran', 'Catatan', 'Diperbarui'],
  BOT_HEADERS: ['ID', 'Pengirim', 'Perintah', 'Diterima', 'Status'],
  WALLET_HEADERS: ['ID Dompet', 'Nama Dompet', 'Jenis', 'Saldo Awal', 'Saldo Saat Ini', 'Aktif', 'Catatan'],
  SAVINGS_HEADERS: ['ID', 'Nama Target', 'Target Nominal', 'Terkumpul', 'Tenggat', 'Status', 'Catatan'],
  SAVINGS_ENTRY_HEADERS: ['ID', 'Tanggal', 'Target Tabungan', 'Jenis', 'Nominal', 'Catatan'],
  RECURRING_HEADERS: ['ID', 'Judul', 'Template', 'Jenis', 'Kategori', 'Nominal', 'Metode', 'Frekuensi', 'Jatuh Tempo', 'Auto Catat', 'Aktif', 'Catatan'],
  TRANSFER_HEADERS: ['ID', 'Tanggal', 'Dari Dompet', 'Ke Dompet', 'Nominal', 'Catatan'],
  CLOSURE_HEADERS: ['Periode', 'Label Periode', 'Status Kunci', 'Total Pemasukan', 'Total Pengeluaran', 'Saldo Akhir', 'Ditutup Oleh', 'Catatan'],
  CATEGORY_HEADERS: ['ID Kategori', 'Nama Kategori', 'Jenis', 'Ikon', 'Warna', 'Aktif'],
  AUDIT_HEADERS: ['Waktu', 'Aktor', 'Aksi', 'ID Data', 'Keterangan'],
  COLORS: { navy: '#123047', teal: '#0F766E', emerald: '#047857', blue: '#0369A1', violet: '#6D28D9', gray: '#475569' }
});

/** Jalankan sekali untuk membuat struktur lengkap & format semua tab DanaFlow. */
function setupDanaFlow() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  if (!ss) throw new Error('Buka Apps Script dari spreadsheet DanaFlow terlebih dahulu.');

  const tx = ensureSheet_(ss, DF.DEFAULT_SHEET, DF.HEADERS, DF.COLORS.navy);
  const bot = ensureSheet_(ss, DF.BOT_SHEET, DF.BOT_HEADERS, DF.COLORS.teal);
  const wallet = ensureSheet_(ss, DF.WALLET_SHEET, DF.WALLET_HEADERS, DF.COLORS.blue);
  const savings = ensureSheet_(ss, DF.SAVINGS_SHEET, DF.SAVINGS_HEADERS, DF.COLORS.emerald);
  const savingsEntry = ensureSheet_(ss, DF.SAVINGS_ENTRY_SHEET, DF.SAVINGS_ENTRY_HEADERS, DF.COLORS.emerald);
  const recurring = ensureSheet_(ss, DF.RECURRING_SHEET, DF.RECURRING_HEADERS, DF.COLORS.violet);
  const transfer = ensureSheet_(ss, DF.TRANSFER_SHEET, DF.TRANSFER_HEADERS, DF.COLORS.blue);
  const closure = ensureSheet_(ss, DF.CLOSURE_SHEET, DF.CLOSURE_HEADERS, DF.COLORS.navy);
  const category = ensureSheet_(ss, DF.CATEGORY_SHEET, DF.CATEGORY_HEADERS, DF.COLORS.teal);
  const audit = ensureSheet_(ss, DF.AUDIT_SHEET, DF.AUDIT_HEADERS, DF.COLORS.gray);

  formatTransactionSheet_(tx);
  formatBotSheet_(bot);
  formatCurrencyCol_(wallet, [4, 5], [160, 180, 130, 140, 150, 80, 220]);
  formatCurrencyCol_(savings, [3, 4], [160, 220, 150, 150, 120, 140, 220]);
  formatCurrencyCol_(savingsEntry, [5], [160, 115, 200, 115, 140, 240]);
  formatCurrencyCol_(recurring, [6], [160, 210, 150, 110, 140, 140, 120, 110, 120, 100, 80, 220]);
  formatCurrencyCol_(transfer, [5], [160, 115, 160, 160, 140, 240]);
  formatCurrencyCol_(closure, [4, 5, 6], [110, 170, 130, 150, 150, 150, 170, 240]);
  formatSimpleSheet_(category, [160, 180, 120, 130, 110, 80]);
  formatSimpleSheet_(audit, [170, 180, 180, 170, 320]);
  createSummaryAndBudgetSheets_(ss);

  ss.setSpreadsheetTimeZone('Asia/Jakarta');
  ss.toast('Semua tab DanaFlow berhasil disiapkan!', 'DanaFlow', 5);
  return { status: 'ok', spreadsheetId: ss.getId(), spreadsheetUrl: ss.getUrl(), sheets: ss.getSheets().map(s => s.getName()) };
}

/** Menu praktis saat spreadsheet dibuka. */
function onOpen() {
  SpreadsheetApp.getUi().createMenu('DanaFlow')
    .addItem('Setup / Perbaiki Semua Tab', 'setupDanaFlow')
    .addItem('Format Ulang Sheet', 'formatDanaFlow')
    .addSeparator()
    .addItem('Info Koneksi Web App', 'showConnectionInfo')
    .addToUi();
}

function formatDanaFlow() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  formatTransactionSheet_(ensureSheet_(ss, DF.DEFAULT_SHEET, DF.HEADERS, DF.COLORS.navy));
  formatBotSheet_(ensureSheet_(ss, DF.BOT_SHEET, DF.BOT_HEADERS, DF.COLORS.teal));
  formatCurrencyCol_(ensureSheet_(ss, DF.WALLET_SHEET, DF.WALLET_HEADERS, DF.COLORS.blue), [4, 5], [160, 180, 130, 140, 150, 80, 220]);
  formatCurrencyCol_(ensureSheet_(ss, DF.SAVINGS_SHEET, DF.SAVINGS_HEADERS, DF.COLORS.emerald), [3, 4], [160, 220, 150, 150, 120, 140, 220]);
  ss.toast('Format DanaFlow diperbarui.', 'DanaFlow', 4);
}

function showConnectionInfo() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  SpreadsheetApp.getUi().alert(
    'DanaFlow siap terhubung penuh.\n\nSpreadsheet ID:\n' + ss.getId() +
    '\n\nURL:\n' + ss.getUrl() +
    '\n\nSetelah Deploy Web App (Anyone), tempel URL /exec di Pengaturan DanaFlow.'
  );
}

function ensureSheet_(ss, name, headers, color) {
  let sh = ss.getSheetByName(name);
  if (!sh) sh = ss.insertSheet(name);
  if (sh.getLastRow() === 0) {
    sh.getRange(1, 1, 1, headers.length).setValues([headers]);
  } else {
    const current = sh.getRange(1, 1, 1, headers.length).getDisplayValues()[0];
    const mismatch = headers.some((h, i) => String(current[i] || '').trim() !== h);
    if (mismatch) {
      throw new Error('Header sheet "' + name + '" tidak sesuai. Pastikan baris 1: ' + headers.join(' | '));
    }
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

function formatCurrencyCol_(sh, currencyCols, widths) {
  widths.forEach((w, i) => sh.setColumnWidth(i + 1, w));
  currencyCols.forEach(c => sh.getRange(2, c, Math.max(sh.getMaxRows() - 1, 1), 1).setNumberFormat('"Rp" #,##0;[Red]("Rp" #,##0)'));
  sh.getRange(1, 1, Math.max(sh.getMaxRows(), 2), widths.length).setVerticalAlignment('middle');
  if (!sh.getFilter()) sh.getRange(1, 1, Math.max(sh.getLastRow(), 1), widths.length).createFilter();
}

function formatSimpleSheet_(sh, widths) {
  widths.forEach((w, i) => sh.setColumnWidth(i + 1, w));
  sh.getRange(1, 1, Math.max(sh.getMaxRows(), 2), widths.length).setVerticalAlignment('middle');
  if (!sh.getFilter()) sh.getRange(1, 1, Math.max(sh.getLastRow(), 1), widths.length).createFilter();
}

function createSummaryAndBudgetSheets_(ss) {
  const templates = {
    'Ringkasan': [
      ['Indikator', 'Nilai'],
      ['Total Pemasukan', '=SUMIF(Transaksi!C:C,"Pemasukan",Transaksi!F:F)+SUMIF(Transaksi!C:C,"INCOME",Transaksi!F:F)'],
      ['Total Pengeluaran', '=SUMIF(Transaksi!C:C,"Pengeluaran",Transaksi!F:F)+SUMIF(Transaksi!C:C,"EXPENSE",Transaksi!F:F)'],
      ['Arus Kas Bersih', '=B2-B3'],
      ['Total Saldo Dompet', '=SUM(Dompet!E:E)'],
      ['Total Target Tabungan Terkumpul', '=SUM(TargetTabungan!D:D)'],
      ['Jumlah Transaksi Tercatat', '=MAX(0,COUNTA(Transaksi!A:A)-1)']
    ],
    'Anggaran': [['ID', 'Bulan', 'Kategori', 'Batas Anggaran', 'Realisasi', 'Sisa', 'Catatan']]
  };
  Object.keys(templates).forEach(name => {
    let sh = ss.getSheetByName(name);
    if (!sh) sh = ss.insertSheet(name);
    if (sh.getLastRow() === 0) sh.getRange(1, 1, templates[name].length, templates[name][0].length).setValues(templates[name]);
    sh.setFrozenRows(1);
    sh.getRange(1, 1, 1, sh.getLastColumn()).setFontWeight('bold').setFontColor('#FFFFFF').setBackground(DF.COLORS.gray);
    if (name === 'Ringkasan') {
      sh.setColumnWidth(1, 240);
      sh.setColumnWidth(2, 190);
      sh.getRange('B2:B6').setNumberFormat('"Rp" #,##0;[Red]("Rp" #,##0)');
    } else {
      sh.autoResizeColumns(1, sh.getLastColumn());
    }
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
        if (command && status === 'PENDING') {
          pending.push({ id: String(r[0] || ('bot_' + i)), sender: String(r[1] || ''), command: command, receivedAt: String(r[3] || '') });
        }
      }
      return json_({ status: 'ok', count: pending.length, data: pending });
    }
    const sh = getTransactionSheet_(ss, p.sheetName);
    const values = sh.getDataRange().getValues();
    const data = [];
    for (let i = 1; i < values.length; i++) {
      const r = values[i];
      if (!r[0] && !r[4]) continue;
      data.push({
        id: String(r[0] || ''),
        tanggal: display_(r[1]),
        jenis: String(r[2] || ''),
        kategori: String(r[3] || ''),
        keterangan: String(r[4] || ''),
        nominal: Number(r[5] || 0),
        metodePembayaran: String(r[6] || 'Cash'),
        catatan: String(r[7] || ''),
        diperbarui: display_(r[8])
      });
    }
    return json_({ status: 'ok', spreadsheetTitle: ss.getName(), sheetName: sh.getName(), count: data.length, data: data });
  } catch (err) {
    return json_({ status: 'error', message: String(err && err.message || err) });
  }
}

/** POST: ping, upsert, delete, syncAll, syncWorkspace, appendAuditLog, bot_enqueue, bot_mark_done. */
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
      for (let i = 1; i < values.length; i++) {
        if (String(values[i][0]) === String(body.commandId)) {
          sh.getRange(i + 1, 5).setValue('DONE');
          return json_({ status: 'ok', message: 'Perintah ditandai selesai.' });
        }
      }
      return json_({ status: 'error', message: 'Perintah tidak ditemukan.' });
    }

    const sh = getTransactionSheet_(ss, body.sheetName);
    if (action === 'ping') return json_({ status: 'ok', spreadsheetTitle: ss.getName(), rowCount: Math.max(0, sh.getLastRow() - 1) });

    lock.waitLock(25000);
    try {
      if (action === 'upsert') {
        if (!body.transaction || !body.transaction.id) throw new Error('transaction.id wajib diisi.');
        upsertTransaction_(sh, body.transaction);
        if (body.auditLog) appendAuditLogs_(ss, [body.auditLog]);
      } else if (action === 'delete') {
        if (!body.transactionId) throw new Error('transactionId wajib diisi.');
        deleteTransaction_(sh, body.transactionId);
        if (body.auditLog) appendAuditLogs_(ss, [body.auditLog]);
      } else if (action === 'syncAll') {
        if (!Array.isArray(body.transactions)) throw new Error('transactions harus berupa array.');
        replaceRows_(sh, DF.HEADERS.length, body.transactions.map(toRow_));
        if (body.auditLog) appendAuditLogs_(ss, [body.auditLog]);
      } else if (action === 'syncWorkspace') {
        if (Array.isArray(body.transactions)) {
          replaceRows_(sh, DF.HEADERS.length, body.transactions.map(toRow_));
        }
        if (Array.isArray(body.wallets)) {
          const wSh = ensureSheet_(ss, DF.WALLET_SHEET, DF.WALLET_HEADERS, DF.COLORS.blue);
          replaceRows_(wSh, DF.WALLET_HEADERS.length, body.wallets.map(toWalletRow_));
        }
        if (Array.isArray(body.savingsGoals)) {
          const sSh = ensureSheet_(ss, DF.SAVINGS_SHEET, DF.SAVINGS_HEADERS, DF.COLORS.emerald);
          replaceRows_(sSh, DF.SAVINGS_HEADERS.length, body.savingsGoals.map(toSavingsGoalRow_));
        }
        if (Array.isArray(body.savingsEntries)) {
          const seSh = ensureSheet_(ss, DF.SAVINGS_ENTRY_SHEET, DF.SAVINGS_ENTRY_HEADERS, DF.COLORS.emerald);
          replaceRows_(seSh, DF.SAVINGS_ENTRY_HEADERS.length, body.savingsEntries.map(toSavingsEntryRow_));
        }
        if (Array.isArray(body.recurringRules)) {
          const rSh = ensureSheet_(ss, DF.RECURRING_SHEET, DF.RECURRING_HEADERS, DF.COLORS.violet);
          replaceRows_(rSh, DF.RECURRING_HEADERS.length, body.recurringRules.map(toRecurringRow_));
        }
        if (Array.isArray(body.walletTransfers)) {
          const tSh = ensureSheet_(ss, DF.TRANSFER_SHEET, DF.TRANSFER_HEADERS, DF.COLORS.blue);
          replaceRows_(tSh, DF.TRANSFER_HEADERS.length, body.walletTransfers.map(toTransferRow_));
        }
        if (Array.isArray(body.monthlyClosures)) {
          const cSh = ensureSheet_(ss, DF.CLOSURE_SHEET, DF.CLOSURE_HEADERS, DF.COLORS.navy);
          replaceRows_(cSh, DF.CLOSURE_HEADERS.length, body.monthlyClosures.map(toClosureRow_));
        }
        if (Array.isArray(body.categories)) {
          const kSh = ensureSheet_(ss, DF.CATEGORY_SHEET, DF.CATEGORY_HEADERS, DF.COLORS.teal);
          replaceRows_(kSh, DF.CATEGORY_HEADERS.length, body.categories.map(toCategoryRow_));
        }
        if (body.auditLog) appendAuditLogs_(ss, [body.auditLog]);
        if (Array.isArray(body.auditLogs) && body.auditLogs.length) appendAuditLogs_(ss, body.auditLogs);
        createSummaryAndBudgetSheets_(ss);
      } else if (action === 'appendAuditLog') {
        const logs = Array.isArray(body.auditLogs) ? body.auditLogs : (body.auditLog ? [body.auditLog] : []);
        appendAuditLogs_(ss, logs);
      } else {
        throw new Error('Action tidak dikenal: ' + action);
      }
    } finally { lock.releaseLock(); }

    return json_({ status: 'ok', message: 'Semua data berhasil disinkronkan ke Google Spreadsheet.' });
  } catch (err) {
    try { if (lock.hasLock()) lock.releaseLock(); } catch (_) {}
    return json_({ status: 'error', message: String(err && err.message || err) });
  }
}

function replaceRows_(sh, colCount, rows) {
  const oldRows = Math.max(0, sh.getLastRow() - 1);
  if (oldRows) sh.getRange(2, 1, oldRows, colCount).clearContent();
  if (rows && rows.length) sh.getRange(2, 1, rows.length, colCount).setValues(rows);
}

function appendAuditLogs_(ss, logs) {
  if (!logs || !logs.length) return;
  const aSh = ensureSheet_(ss, DF.AUDIT_SHEET, DF.AUDIT_HEADERS, DF.COLORS.gray);
  const rows = logs.map(l => [
    String(l.waktu || display_(new Date())),
    String(l.aktor || 'Pengguna DanaFlow'),
    String(l.aksi || ''),
    String(l.idData || ''),
    String(l.keterangan || '')
  ]);
  aSh.getRange(aSh.getLastRow() + 1, 1, rows.length, DF.AUDIT_HEADERS.length).setValues(rows);
}

function toRow_(t) {
  const amount = Number(t.nominal || 0);
  if (!isFinite(amount) || amount < 0) throw new Error('Nominal transaksi tidak valid.');
  return [String(t.id || ''), String(t.tanggal || ''), String(t.jenis || ''), String(t.kategori || ''), String(t.keterangan || ''), amount, String(t.metodePembayaran || 'Cash'), String(t.catatan || ''), String(t.diperbarui || new Date().toISOString())];
}

function toWalletRow_(w) {
  return [String(w.id || ''), String(w.nama || ''), String(w.jenis || ''), Number(w.saldoAwal || 0), Number(w.saldoSaatIni || 0), String(w.aktif || 'Ya'), String(w.catatan || '')];
}

function toSavingsGoalRow_(g) {
  return [String(g.id || ''), String(g.namaTarget || ''), Number(g.targetNominal || 0), Number(g.terkumpul || 0), String(g.tenggat || ''), String(g.status || ''), String(g.catatan || '')];
}

function toSavingsEntryRow_(e) {
  return [String(e.id || ''), String(e.tanggal || ''), String(e.targetTabungan || ''), String(e.jenis || ''), Number(e.nominal || 0), String(e.catatan || '')];
}

function toRecurringRow_(r) {
  return [String(r.id || ''), String(r.judul || ''), String(r.template || ''), String(r.jenis || ''), String(r.kategori || ''), Number(r.nominal || 0), String(r.metode || ''), String(r.frekuensi || ''), String(r.jatuhTempo || ''), String(r.autoCatat || 'Ya'), String(r.aktif || 'Ya'), String(r.catatan || '')];
}

function toTransferRow_(t) {
  return [String(t.id || ''), String(t.tanggal || ''), String(t.dariDompet || ''), String(t.keDompet || ''), Number(t.nominal || 0), String(t.catatan || '')];
}

function toClosureRow_(c) {
  return [String(c.periode || ''), String(c.labelPeriode || ''), String(c.statusKunci || ''), Number(c.totalPemasukan || 0), Number(c.totalPengeluaran || 0), Number(c.saldoAkhir || 0), String(c.ditutupOleh || ''), String(c.catatan || '')];
}

function toCategoryRow_(c) {
  return [String(c.id || ''), String(c.nama || ''), String(c.jenis || ''), String(c.ikon || ''), String(c.warna || ''), String(c.aktif || 'Ya')];
}

function upsertTransaction_(sh, t) {
  const row = toRow_(t);
  if (!row[0]) throw new Error('ID transaksi kosong.');
  const last = sh.getLastRow();
  if (last > 1) {
    const ids = sh.getRange(2, 1, last - 1, 1).getDisplayValues();
    for (let i = 0; i < ids.length; i++) {
      if (ids[i][0] === row[0]) {
        sh.getRange(i + 2, 1, 1, DF.HEADERS.length).setValues([row]);
        return;
      }
    }
  }
  sh.appendRow(row);
}

function deleteTransaction_(sh, id) {
  const last = sh.getLastRow();
  if (last < 2) return;
  const ids = sh.getRange(2, 1, last - 1, 1).getDisplayValues();
  for (let i = ids.length - 1; i >= 0; i--) {
    if (ids[i][0] === String(id)) sh.deleteRow(i + 2);
  }
}

function display_(value) {
  if (value instanceof Date) return Utilities.formatDate(value, Session.getScriptTimeZone() || 'Asia/Jakarta', 'yyyy-MM-dd HH:mm:ss');
  return String(value == null ? '' : value);
}
""".trimIndent()

    val connectionGuideSteps: List<Pair<String, String>> = listOf(
        "1. Buat Google Spreadsheet Baru" to
            "Buka Google Sheets (sheets.google.com) dengan akun Google Anda, buat spreadsheet baru misalnya bernama 'Keuangan DanaFlow'.",
        "2. Pasang Kode setup.gs / Apps Script & Jalankan setupDanaFlow()" to
            "Klik menu Ekstensi (Extensions) > Apps Script. Tempel seluruh Kode Apps Script DanaFlow ke file setup.gs / Code.gs, Simpan, lalu jalankan fungsi setupDanaFlow() sekali untuk otomatis membuat semua tab (Transaksi, BotWA, Dompet, TargetTabungan, RiwayatTabungan, Tagihan, TransferDompet, TutupBuku, Kategori, Ringkasan, AuditLog).",
        "3. Deploy sebagai Web App" to
            "Klik Terapkan (Deploy) > Deployment Baru > pilih Aplikasi Web (Web App). Atur 'Jalankan sebagai (Execute as)': Saya (Me), dan 'Yang memiliki akses (Who has access)': Siapa saja (Anyone). Klik Terapkan lalu salin URL Web App (/exec).",
        "4. Hubungkan di Menu Pengaturan" to
            "Tempel URL Google Spreadsheet (atau Spreadsheet ID) dan URL Web App Apps Script ke menu Pengaturan > Koneksi Google Spreadsheet, tekan 'Uji Koneksi', 'Simpan', lalu tekan 'Backup' untuk mencatat seluruh data aplikasi ke Spreadsheet.",
        "5. Sinkronisasi Otomatis Semua Data" to
            "Saat Sinkronisasi Otomatis aktif, setiap Transaksi, Mutasi Dompet, Transfer, Tabungan, Tagihan, Kategori, Tutup Buku, dan AuditLog tercatat otomatis ke tab masing-masing di Spreadsheet."
    )

    val deploymentAndInstallGuide: List<Pair<String, String>> = listOf(
        "Build & Distribusi APK / Google Play" to
            "Aplikasi DanaFlow dapat diekspor sebagai APK/AAB melalui menu Settings > Export APK/AAB untuk diinstal langsung atau dipublikasikan ke Google Play Store.",
        "Instalasi di HP Android" to
            "Unduh file APK DanaFlow atau buka versi web/PWA di Google Chrome Android, ketuk ikon menu titik tiga di pojok kanan atas, lalu pilih 'Instal aplikasi' / 'Tambahkan ke layar utama'.",
        "Akses di iPhone / iPad (iOS Safari)" to
            "Jika Anda menjalankan versi web pendamping atau mengakses Google Spreadsheet langsung di iPhone: buka tautan di Safari, ketuk ikon Bagikan (Share) di bagian bawah, lalu pilih 'Add to Home Screen' (Tambahkan ke Layar Utama).",
        "Keamanan & Ketahanan Offline" to
            "Semua data transaksi tersimpan aman per akun Google (UID terisolasi di Firebase Firestore dengan aturan keamanan zero-trust) dan otomatis tersimpan di cache lokal saat offline, lalu disinkronkan saat koneksi internet kembali."
    )

    data class BotWaFreeMethod(
        val id: String,
        val chipLabel: String,
        val title: String,
        val badge: String,
        val summary: String,
        val steps: List<Pair<String, String>>,
        val payloadLabel: String? = null,
        val payloadTemplate: String? = null
    )

    val whatsappBotWebhookPayloadSample: String = """
{
  "action": "bot_enqueue",
  "sender": "6281234567890",
  "command": "/catat Kopi susu 28rb pakai QRIS"
}
""".trimIndent()

    val autoResponderPayloadSample: String = """
{
  "action": "bot_enqueue",
  "sender": "%sender%",
  "command": "%message%"
}
""".trimIndent()

    val whatsappBotFreeMethods: List<BotWaFreeMethod> = listOf(
        BotWaFreeMethod(
            id = "share",
            chipLabel = "1. Tanpa Bot (Termudah)",
            title = "Cara 1: Share Langsung dari WhatsApp (Tanpa Bot)",
            badge = "100% Gratis • Nol Setup • Tanpa Server",
            summary = "Tidak perlu instal aplikasi bot tambahan, tanpa API berbayar, dan tanpa coding. Cocok untuk pemakaian harian paling cepat.",
            steps = listOf(
                "1. Tulis Perintah atau Foto Nota di WhatsApp" to
                    "Kirim pesan transaksi (contoh: /catat Makan siang 35rb pakai QRIS) atau foto struk belanja ke chat 'Anda (Message Yourself)' di WhatsApp.",
                "2. Tekan Tahan & Bagikan ke DanaFlow" to
                    "Tekan dan tahan pesan teks atau foto nota tersebut, ketuk ikon Bagikan (Share), lalu pilih aplikasi DanaFlow.",
                "3. AI Konfirmasi & Otomatis Masuk Spreadsheet" to
                    "DanaFlow langsung memproses perintah atau membaca foto nota dengan AI. Ketuk Simpan untuk mencatat ke aplikasi dan memperbarui Google Spreadsheet."
            )
        ),
        BotWaFreeMethod(
            id = "autoresponder",
            chipLabel = "2. Bot HP Gratis",
            title = "Cara 2: Bot Otomatis Gratis di HP (AutoResponder + Apps Script)",
            badge = "100% Gratis • Tanpa Sewa Server/VPS",
            summary = "Menangkap chat perintah WhatsApp otomatis dari HP Android memakai Google Apps Script (gratis dari Google) dan aplikasi gratis AutoResponder for WA / WhatsAuto.",
            steps = listOf(
                "1. Pasang & Deploy Google Apps Script (Gratis)" to
                    "Salin 'Kode Google Apps Script' di panduan ini ke Google Spreadsheet Anda (Ekstensi > Apps Script), lalu pilih Terapkan > Deployment Baru > Aplikasi Web (Jalankan sebagai: Saya, Yang memiliki akses: Siapa saja) dan salin URL Web App (/exec).",
                "2. Instal AutoResponder for WA / WhatsAuto (Gratis)" to
                    "Unduh aplikasi gratis 'AutoResponder for WA' (atau 'WhatsAuto') di Google Play Store, lalu aktifkan izin akses notifikasi agar bisa membaca pesan perintah WA.",
                "3. Buat Aturan Kata Kunci Perintah" to
                    "Buat Rule baru dan isi pesan yang diterima dengan awalan perintah seperti /catat*, /saldo, /untung, /tagihan, atau /notif (aktifkan Pattern Matching / Starts With).",
                "4. Tempel URL Web App & JSON Gratis di Bawah" to
                    "Aktifkan opsi 'Connect to Web Server / Webhook', pilih metode POST, tempel URL Web App Apps Script Anda, lalu tempel template JSON di bawah pada Body/Request.",
                "5. Tarik Antrean Bot di DanaFlow" to
                    "Setiap ada pesan masuk, perintah otomatis tersimpan gratis di tab BotWA Spreadsheet. Buka DanaFlow > logo AI > Bot WA & Suara > ketuk 'Tarik Antrean Bot' untuk mencatatnya."
            ),
            payloadLabel = "Template JSON untuk AutoResponder for WA (POST Body):",
            payloadTemplate = autoResponderPayloadSample
        ),
        BotWaFreeMethod(
            id = "webhook",
            chipLabel = "3. Webhook Cloud Gratis",
            title = "Cara 3: Webhook Gratis (Pipedream / Make / Meta Cloud API)",
            badge = "Gratis Kuota Free Tier • Cocok Otomasi 24 Jam",
            summary = "Jika Anda memakai workflow gratis di cloud (Pipedream/Make Free Tier) atau WhatsApp Cloud API Resmi Meta (gratis 1.000 percakapan layanan/bulan), cukup kirim HTTP POST ke Apps Script.",
            steps = listOf(
                "1. Gunakan Apps Script Web App sebagai Server Gratis" to
                    "URL Web App (/exec) dari Google Apps Script DanaFlow bertindak sebagai endpoint penerima webhook 100% gratis tanpa biaya sewa server.",
                "2. Kirim HTTP POST (Content-Type: application/json)" to
                    "Arahkan webhook bot/platform Anda ke URL Web App Apps Script dengan body JSON standar di bawah agar perintah masuk ke tab BotWA.",
                "3. Proses di Aplikasi & Balas Info Saldo/Untung Gratis" to
                    "Tarik perintah di tab Bot WA & Suara untuk diproses ke Transaksi & Spreadsheet. Untuk kirim ringkasan saldo, keuntungan, dan peringatan balik ke WhatsApp, tekan 'Kirim Info ke WA' (gratis via WhatsApp di HP)."
            ),
            payloadLabel = "Payload JSON Standar Webhook (POST ke URL Apps Script):",
            payloadTemplate = whatsappBotWebhookPayloadSample
        )
    )

    val whatsappBotCommandExamples: List<Pair<String, String>> = listOf(
        "/catat <keterangan> <nominal> <metode>" to
            "Mencatat pemasukan atau pengeluaran via AI (contoh: /catat Belanja bahan 125rb transfer bank), lalu masuk ke aplikasi & Google Spreadsheet.",
        "/saldo" to
            "Menampilkan Total Saldo Terkini beserta rincian Rekening Bank, Dompet Tunai, dan E-Wallet.",
        "/untung" to
            "Menampilkan pemasukan, pengeluaran, dan Keuntungan / Selisih bulan berjalan.",
        "/tagihan" to
            "Mengecek daftar Tagihan rutin (listrik, internet, cicilan, sewa) yang akan jatuh tempo.",
        "/notif" to
            "Menampilkan peringatan saldo menipis, dompet defisit, dan tagihan mendesak.",
        "/laporan" to
            "Mengirim ringkasan lengkap saldo, arus kas bulanan, multi-dompet, dan notifikasi penting."
    )

    val whatsappBotGuideSteps: List<Pair<String, String>> =
        whatsappBotFreeMethods.first().steps
}
