import jsPDF from 'jspdf';
import autoTable from 'jspdf-autotable';

export function printBookLabelsPdf(copies) {
  const doc = new jsPDF();
  doc.setFontSize(14);
  doc.text('Library Book Accession & Rack Labels', 14, 15);
  autoTable(doc, {
    startY: 22,
    head: [['Accession / Barcode', 'Book Title', 'Call Number', 'Rack', 'Type']],
    body: copies.map(c => [
      c.accessionNo,
      c.title,
      c.callNumber || '-',
      c.rackLocation || '-',
      c.circulationType
    ])
  });
  doc.save('library-book-labels.pdf');
}

export function printFineReceiptPdf(fine) {
  const doc = new jsPDF();
  doc.setFontSize(16);
  doc.text('Central Academic Library — Fine Receipt', 14, 18);
  doc.setFontSize(11);
  doc.text(`Receipt No: ${fine.receiptNo || fine.fineNo}`, 14, 30);
  doc.text(`Member: ${fine.memberCode} — ${fine.memberName}`, 14, 38);
  doc.text(`Book: ${fine.accessionNo} — ${fine.bookTitle}`, 14, 46);
  doc.text(`Fine Type: ${fine.fineType}`, 14, 54);
  doc.text(`Assessed: Rs. ${fine.assessedAmount} | Paid: Rs. ${fine.paidAmount} | Waived: Rs. ${fine.waivedAmount}`, 14, 62);
  doc.text(`Status: ${fine.status}`, 14, 70);
  doc.save(`fine-receipt-${fine.fineNo}.pdf`);
}

export function printNoDuesPdf(cert, clearance) {
  const doc = new jsPDF();
  doc.setFontSize(18);
  doc.text('CENTRAL ACADEMIC LIBRARY', 105, 22, { align: 'center' });
  doc.setFontSize(14);
  doc.text('NO-DUES CLEARANCE CERTIFICATE', 105, 32, { align: 'center' });
  doc.setFontSize(11);
  doc.text(`Certificate No: ${cert.certificateNo}`, 20, 50);
  doc.text(`Issued Date: ${new Date(cert.issuedAt).toLocaleString()}`, 20, 58);
  doc.text(`Student / Member Name: ${clearance.memberName}`, 20, 74);
  doc.text(`Roll / Member Code: ${clearance.memberCode}`, 20, 82);
  doc.text(`Department / Batch: ${clearance.department || '-'} / ${clearance.batchYear || '-'}`, 20, 90);
  doc.text('This is to certify that the above member has returned all library books', 20, 108);
  doc.text('and has zero outstanding library fines as of the certificate issue date.', 20, 116);
  if (Number(cert.refundedDepositAmount) > 0) {
    doc.text(`Caution Deposit Refunded: Rs. ${cert.refundedDepositAmount}`, 20, 128);
  }
  doc.text(`Issued By: ${cert.issuedBy || 'Librarian'}`, 20, 148);
  doc.save(`no-dues-${clearance.memberCode}.pdf`);
}
