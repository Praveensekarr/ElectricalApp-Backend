package com.balajielectricals.store.service;

import com.balajielectricals.store.config.StoreProperties;
import com.balajielectricals.store.domain.Order;
import com.balajielectricals.store.domain.OrderItem;
import com.balajielectricals.store.domain.OrderStatus;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;

@Service
public class InvoicePdfGenerator {

    private static final Logger log = LoggerFactory.getLogger(InvoicePdfGenerator.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd-MMM-yyyy");

    private final StoreProperties store;

    public InvoicePdfGenerator(StoreProperties store) {
        this.store = store;
    }

    public byte[] generateInvoicePdf(Order order) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 25, 25, 25, 25);

        try {
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(220, 38, 38));
            Font subtitleFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);
            Font sectionTitleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.BLACK);
            Font regularFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);
            Font smallFont = FontFactory.getFont(FontFactory.HELVETICA, 7, Color.GRAY);

            // 1. Header Table (Store Name / GSTIN on left, TAX INVOICE title on right)
            PdfPTable headerTable = new PdfPTable(2);
            headerTable.setWidthPercentage(100);
            headerTable.setWidths(new float[]{65f, 35f});

            // Store details
            PdfPCell storeCell = new PdfPCell();
            storeCell.setBorder(Rectangle.NO_BORDER);
            storeCell.addElement(new Paragraph(store.name().toUpperCase(), titleFont));
            storeCell.addElement(new Paragraph(store.address(), subtitleFont));
            storeCell.addElement(new Paragraph("GSTIN: " + store.gstin() + " | Phone: " + String.join(", ", store.phones()), subtitleFont));
            headerTable.addCell(storeCell);

            // Invoice details
            PdfPCell invoiceMetaCell = new PdfPCell();
            invoiceMetaCell.setBorder(Rectangle.NO_BORDER);
            invoiceMetaCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            boolean cancelled = order.getStatus() == OrderStatus.CANCELLED;
            String heading = cancelled ? "GST TAX INVOICE (CANCELLED)" : "GST TAX INVOICE";
            Paragraph pTaxInv = new Paragraph(heading, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12,
                    cancelled ? new Color(185, 28, 28) : new Color(15, 23, 42)));
            pTaxInv.setAlignment(Element.ALIGN_RIGHT);
            invoiceMetaCell.addElement(pTaxInv);

            String invNo = order.getInvoiceNumber() != null ? order.getInvoiceNumber() : "UNASSIGNED";
            Paragraph pInvNum = new Paragraph("Invoice No: " + invNo, boldFont);
            pInvNum.setAlignment(Element.ALIGN_RIGHT);
            invoiceMetaCell.addElement(pInvNum);

            if (order.getOrderRef() != null) {
                Paragraph pRef = new Paragraph("Order Ref: " + order.getOrderRef(), smallFont);
                pRef.setAlignment(Element.ALIGN_RIGHT);
                invoiceMetaCell.addElement(pRef);
            }

            String invDate = order.getInvoiceDate() != null ? order.getInvoiceDate().format(DATE_FMT) : "PENDING";
            Paragraph pInvDate = new Paragraph("Date: " + invDate, regularFont);
            pInvDate.setAlignment(Element.ALIGN_RIGHT);
            invoiceMetaCell.addElement(pInvDate);

            Paragraph pStatus = new Paragraph("Status: " + order.getStatus() + " (" + order.getPaymentStatus() + ")", boldFont);
            pStatus.setAlignment(Element.ALIGN_RIGHT);
            invoiceMetaCell.addElement(pStatus);

            headerTable.addCell(invoiceMetaCell);
            document.add(headerTable);

            document.add(new Paragraph(" "));

            // 2. Bill To & Fulfillment Table
            PdfPTable partyTable = new PdfPTable(2);
            partyTable.setWidthPercentage(100);
            partyTable.setWidths(new float[]{50f, 50f});

            PdfPCell billToHeader = new PdfPCell(new Phrase("BILL TO (CUSTOMER DETAILS)", sectionTitleFont));
            billToHeader.setBackgroundColor(new Color(30, 41, 59));
            billToHeader.setPadding(4);
            partyTable.addCell(billToHeader);

            PdfPCell dispatchHeader = new PdfPCell(new Phrase("FULFILLMENT & DELIVERY", sectionTitleFont));
            dispatchHeader.setBackgroundColor(new Color(30, 41, 59));
            dispatchHeader.setPadding(4);
            partyTable.addCell(dispatchHeader);

            PdfPCell billToCell = new PdfPCell();
            billToCell.setPadding(5);
            billToCell.addElement(new Paragraph(order.getBuyerName(), boldFont));
            billToCell.addElement(new Paragraph("Mobile: " + order.getBuyerPhone(), regularFont));
            billToCell.addElement(new Paragraph("Address: " + order.getBuyerAddress(), regularFont));
            if (order.getBuyerGstin() != null && !order.getBuyerGstin().isBlank()) {
                billToCell.addElement(new Paragraph("Buyer GSTIN: " + order.getBuyerGstin(), boldFont));
            }
            partyTable.addCell(billToCell);

            PdfPCell dispatchCell = new PdfPCell();
            dispatchCell.setPadding(5);
            dispatchCell.addElement(new Paragraph("Method: " + (order.getFulfillment() != null ? order.getFulfillment() : "Standard"), boldFont));
            if (order.getEstimatedDeliveryTime() != null && !order.getEstimatedDeliveryTime().isBlank()) {
                dispatchCell.addElement(new Paragraph("Estimated Time: " + order.getEstimatedDeliveryTime(), boldFont));
            }
            dispatchCell.addElement(new Paragraph("Place of Supply: " + (order.getBuyerGstin() != null && !order.getBuyerGstin().startsWith("33") ? "Inter-State (IGST)" : "Tamil Nadu (33)"), regularFont));
            partyTable.addCell(dispatchCell);

            document.add(partyTable);
            document.add(new Paragraph(" "));

            // 3. Itemized Products Table
            PdfPTable itemsTable = new PdfPTable(6);
            itemsTable.setWidthPercentage(100);
            itemsTable.setWidths(new float[]{6f, 44f, 15f, 10f, 12f, 13f});

            String[] headers = {"#", "Item Description", "Brand", "Qty", "Unit Price", "Total (₹)"};
            for (String h : headers) {
                PdfPCell c = new PdfPCell(new Phrase(h, sectionTitleFont));
                c.setBackgroundColor(new Color(220, 38, 38));
                c.setPadding(4);
                c.setHorizontalAlignment(h.equals("Qty") || h.equals("Unit Price") || h.equals("Total (₹)") ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                itemsTable.addCell(c);
            }

            int idx = 1;
            for (OrderItem it : order.getItems()) {
                PdfPCell c1 = new PdfPCell(new Phrase(String.valueOf(idx++), smallFont));
                c1.setPadding(4);
                itemsTable.addCell(c1);

                PdfPCell c2 = new PdfPCell();
                c2.setPadding(4);
                c2.addElement(new Paragraph(it.getProductName(), boldFont));
                if (it.isBulkApplied()) {
                    c2.addElement(new Paragraph("Bulk Contractor Rate Applied", smallFont));
                }
                itemsTable.addCell(c2);

                PdfPCell c3 = new PdfPCell(new Phrase(it.getBrand(), regularFont));
                c3.setPadding(4);
                itemsTable.addCell(c3);

                PdfPCell c4 = new PdfPCell(new Phrase(String.valueOf(it.getQuantity()), regularFont));
                c4.setPadding(4);
                c4.setHorizontalAlignment(Element.ALIGN_RIGHT);
                itemsTable.addCell(c4);

                PdfPCell c5 = new PdfPCell(new Phrase("₹" + it.getUnitPrice(), regularFont));
                c5.setPadding(4);
                c5.setHorizontalAlignment(Element.ALIGN_RIGHT);
                itemsTable.addCell(c5);

                PdfPCell c6 = new PdfPCell(new Phrase("₹" + it.getLineTotal(), boldFont));
                c6.setPadding(4);
                c6.setHorizontalAlignment(Element.ALIGN_RIGHT);
                itemsTable.addCell(c6);
            }

            document.add(itemsTable);
            document.add(new Paragraph(" "));

            // 4. Totals and GST Breakdown Table
            PdfPTable summaryTable = new PdfPTable(2);
            summaryTable.setWidthPercentage(100);
            summaryTable.setWidths(new float[]{60f, 40f});

            PdfPCell notesCell = new PdfPCell();
            notesCell.setBorder(Rectangle.NO_BORDER);
            notesCell.addElement(new Paragraph("Terms & Conditions:", boldFont));
            notesCell.addElement(new Paragraph("1. Goods once sold will be replaced only under manufacturer warranty terms.", smallFont));
            notesCell.addElement(new Paragraph("2. All electrical wiring must be installed with ISI rated conduit & breakers.", smallFont));
            notesCell.addElement(new Paragraph("3. UPI Payment: 9442190934@upi (Balaji Electricals)", boldFont));
            summaryTable.addCell(notesCell);

            PdfPTable totalsTable = new PdfPTable(2);
            totalsTable.setWidthPercentage(100);
            totalsTable.setWidths(new float[]{60f, 40f});

            addTotalRow(totalsTable, "Subtotal (Inclusive):", "₹" + order.getSubtotal(), regularFont);
            if (order.getCouponDiscount().compareTo(BigDecimal.ZERO) > 0) {
                addTotalRow(totalsTable, "Coupon Discount (" + order.getCouponCode() + "):", "-₹" + order.getCouponDiscount(), regularFont);
            }
            addTotalRow(totalsTable, "Taxable Value (Net):", "₹" + order.getTaxableValue(), regularFont);

            if (order.getIgst().compareTo(BigDecimal.ZERO) > 0) {
                addTotalRow(totalsTable, "IGST (18%):", "₹" + order.getIgst(), regularFont);
            } else {
                addTotalRow(totalsTable, "CGST (9%):", "₹" + order.getCgst(), regularFont);
                addTotalRow(totalsTable, "SGST (9%):", "₹" + order.getSgst(), regularFont);
            }

            // Grand Total Row
            PdfPCell gtLabel = new PdfPCell(new Phrase("GRAND TOTAL:", sectionTitleFont));
            gtLabel.setBackgroundColor(new Color(220, 38, 38));
            gtLabel.setPadding(5);
            totalsTable.addCell(gtLabel);

            PdfPCell gtVal = new PdfPCell(new Phrase("₹" + order.getGrandTotal(), sectionTitleFont));
            gtVal.setBackgroundColor(new Color(220, 38, 38));
            gtVal.setHorizontalAlignment(Element.ALIGN_RIGHT);
            gtVal.setPadding(5);
            totalsTable.addCell(gtVal);

            PdfPCell totalsWrapperCell = new PdfPCell(totalsTable);
            totalsWrapperCell.setBorder(Rectangle.NO_BORDER);
            summaryTable.addCell(totalsWrapperCell);

            document.add(summaryTable);

            // 5. Signatory Footer
            document.add(new Paragraph(" "));
            Paragraph signatory = new Paragraph("For BALAJI ELECTRICALS\n\n\nAuthorised Signatory", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.BLACK));
            signatory.setAlignment(Element.ALIGN_RIGHT);
            document.add(signatory);

            document.close();
            return out.toByteArray();
        } catch (DocumentException e) {
            log.error("Failed to generate PDF for order {}: {}", order.getInvoiceNumber(), e.getMessage(), e);
            throw new RuntimeException("Could not generate invoice PDF", e);
        }
    }

    private void addTotalRow(PdfPTable table, String label, String value, Font font) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, font));
        c1.setBorder(Rectangle.NO_BORDER);
        c1.setPadding(2);
        table.addCell(c1);

        PdfPCell c2 = new PdfPCell(new Phrase(value, font));
        c2.setBorder(Rectangle.NO_BORDER);
        c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c2.setPadding(2);
        table.addCell(c2);
    }
}

