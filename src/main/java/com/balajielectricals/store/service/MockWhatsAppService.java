package com.balajielectricals.store.service;

import com.balajielectricals.store.config.AppProperties;
import com.balajielectricals.store.domain.ElectricianBooking;
import com.balajielectricals.store.domain.Order;
import com.balajielectricals.store.domain.OrderItem;
import com.balajielectricals.store.domain.PaymentMethod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;

@Service
@ConditionalOnProperty(name = "app.whatsapp.provider", havingValue = "mock", matchIfMissing = true)
public class MockWhatsAppService implements WhatsAppNotificationService {

    private static final Logger log = LoggerFactory.getLogger(MockWhatsAppService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd-MMM-yyyy");

    private final AppProperties props;

    public MockWhatsAppService(AppProperties props) {
        this.props = props;
        log.info("Initialized MockWhatsAppService (Local Dev Mode). Messages and PDFs will be logged/saved locally.");
    }

    @Override
    public void notifyOrderPlacedCustomer(Order order) {
        if (!order.isWhatsappOptIn()) {
            log.info("Order {}: Customer opted out of WhatsApp updates.", order.getOrderRef());
            return;
        }

        String targetPhone = getCustomerWhatsAppNumber(order);
        boolean isCash = order.getPaymentMethod() == PaymentMethod.CASH_AT_STORE;
        StringBuilder sb = new StringBuilder();
        sb.append("\n==================== [WHATSAPP DISPATCH: ORDER PLACED (CUSTOMER)] ====================\n");
        sb.append("To: +91 ").append(targetPhone).append("\n");
        sb.append("--------------------------------------------------------------------------------------\n");
        sb.append("Hello ").append(order.getBuyerName()).append(",\n\n");
        sb.append("Thank you for your order with *Balaji Electricals, Kalangani*!\n");
        sb.append("We have received your order *").append(order.getOrderRef()).append("*.\n\n");
        sb.append("*Order Summary:*\n");
        for (OrderItem it : order.getItems()) {
            sb.append("• ").append(it.getQuantity()).append("x ").append(it.getProductName())
              .append(" - ₹").append(it.getLineTotal()).append("\n");
        }
        sb.append("\n*Total Amount:* ₹").append(order.getGrandTotal()).append("\n");
        sb.append("*Payment Status:* ").append(isCash ? "Pay at Store / Cash" : "Awaiting UPI Payment").append("\n");
        sb.append("*Fulfillment:* ").append(order.getFulfillment() != null ? order.getFulfillment() : "Site Delivery").append("\n\n");
        if (isCash) {
            sb.append("Our team will confirm your order shortly. Official GST bill will be issued on confirmation.\n");
        } else {
            sb.append("Status: *Awaiting your UPI payment*. Once payment is verified, your official GST invoice & delivery ETA will be sent.\n");
        }
        String baseUrl = (props.frontendBaseUrl() == null || props.frontendBaseUrl().isBlank()
                ? "http://localhost:5173"
                : props.frontendBaseUrl()).replaceAll("/+$", "");
        sb.append("Track, pay or cancel: ").append(baseUrl)
          .append("/?order=").append(order.getId())
          .append("&t=").append(order.getPublicToken()).append("\n");
        sb.append("Store Desk: 94421 90934 | 97897 76313\n");
        sb.append("======================================================================================\n");

        log.info(sb.toString());
    }

    @Override
    public void notifyOrderPlacedStoreAlert(Order order) {
        String storePhone = props.whatsapp().storeAlertPhone();
        StringBuilder sb = new StringBuilder();
        sb.append("\n==================== [WHATSAPP DISPATCH: NEW ORDER (STORE DESK)] ====================\n");
        sb.append("To Store Desk: +").append(storePhone).append("\n");
        sb.append("--------------------------------------------------------------------------------------\n");
        sb.append("🚨 *NEW ORDER RECEIVED* - ").append(order.getOrderRef()).append("\n\n");
        sb.append("*Customer:* ").append(order.getBuyerName()).append(" (Phone: ").append(order.getBuyerPhone()).append(")\n");
        sb.append("*Address:* ").append(order.getBuyerAddress()).append("\n");
        if (order.getBuyerGstin() != null && !order.getBuyerGstin().isBlank()) {
            sb.append("*GSTIN:* ").append(order.getBuyerGstin()).append("\n");
        }
        sb.append("*Payment Method:* ").append(order.getPaymentMethod()).append(" (Awaiting payment/confirmation)\n");
        sb.append("*Fulfillment:* ").append(order.getFulfillment()).append("\n");
        sb.append("*Total Value:* ₹").append(order.getGrandTotal()).append(" (Items: ").append(order.getItems().size()).append(")\n\n");
        sb.append("👉 Open Admin Portal to review and verify payment.\n");
        sb.append("======================================================================================\n");

        log.info(sb.toString());
    }

    @Override
    public void notifyOrderConfirmedCustomer(Order order, byte[] invoicePdf) {
        if (!order.isWhatsappOptIn()) {
            log.info("Order {}: Customer opted out of WhatsApp updates.", order.getInvoiceNumber());
            return;
        }

        String targetPhone = getCustomerWhatsAppNumber(order);
        String savedPdfPath = savePdfToDisk(order.getInvoiceNumber(), invoicePdf);

        StringBuilder sb = new StringBuilder();
        sb.append("\n==================== [WHATSAPP DISPATCH: ORDER CONFIRMED (CUSTOMER)] ====================\n");
        sb.append("To: +91 ").append(targetPhone).append("\n");
        sb.append("📎 Attached Document: ").append(savedPdfPath).append("\n");
        sb.append("--------------------------------------------------------------------------------------\n");
        sb.append("Dear ").append(order.getBuyerName()).append(",\n\n");
        sb.append("✅ Great news! Your order *#").append(order.getInvoiceNumber()).append("* has been *CONFIRMED* by Balaji Electricals.\n\n");
        sb.append("*GST Tax Invoice Details:*\n");
        sb.append("• Invoice No: ").append(order.getInvoiceNumber()).append("\n");
        sb.append("• Date: ").append(order.getInvoiceDate().format(DATE_FMT)).append("\n");
        sb.append("• Taxable Value: ₹").append(order.getTaxableValue()).append("\n");
        if (order.getIgst().signum() > 0) {
            sb.append("• IGST (18%): ₹").append(order.getIgst()).append("\n");
        } else {
            sb.append("• CGST (9%): ₹").append(order.getCgst()).append("\n");
            sb.append("• SGST (9%): ₹").append(order.getSgst()).append("\n");
        }
        sb.append("• *Grand Total:* ₹").append(order.getGrandTotal()).append("\n");
        sb.append("• Payment Status: ").append(order.getPaymentStatus()).append("\n\n");

        if (order.getEstimatedDeliveryTime() != null && !order.getEstimatedDeliveryTime().isBlank()) {
            sb.append("⏱ *Estimated Delivery / Ready Time:* ").append(order.getEstimatedDeliveryTime()).append("\n\n");
        }

        sb.append("📄 Your official GST Tax Invoice PDF is attached to this message.\n");
        sb.append("For queries or quick updates, reply directly to this chat or call 94421 90934.\n");
        sb.append("======================================================================================\n");

        log.info(sb.toString());
    }

    @Override
    public void notifyOrderDeliveredCustomer(Order order) {
        if (!order.isWhatsappOptIn()) {
            return;
        }
        String targetPhone = getCustomerWhatsAppNumber(order);
        StringBuilder sb = new StringBuilder();
        sb.append("\n==================== [WHATSAPP DISPATCH: ORDER DELIVERED] ====================\n");
        sb.append("To: +91 ").append(targetPhone).append("\n");
        sb.append("------------------------------------------------------------------------------\n");
        sb.append("Dear ").append(order.getBuyerName()).append(",\n\n");
        sb.append("📦 Your order *#").append(order.getInvoiceNumber()).append("* (₹").append(order.getGrandTotal()).append(") has been *DELIVERED*!\n");
        sb.append("• Payment Status: ").append(order.getPaymentStatus()).append("\n\n");
        sb.append("Thank you for choosing *Balaji Electricals, Kalangani*! For support or electrician services, call 94421 90934.\n");
        sb.append("==============================================================================\n");

        log.info(sb.toString());
    }

    @Override
    public void notifyOrderCancelledCustomer(Order order) {
        if (!order.isWhatsappOptIn()) {
            return;
        }
        String targetPhone = getCustomerWhatsAppNumber(order);
        String docNo = docRef(order);
        StringBuilder sb = new StringBuilder();
        sb.append("\n==================== [WHATSAPP DISPATCH: ORDER CANCELLED] ====================\n");
        sb.append("To: +91 ").append(targetPhone).append("\n");
        sb.append("------------------------------------------------------------------------------\n");
        sb.append("Dear ").append(order.getBuyerName()).append(",\n\n");
        sb.append("Your order *").append(docNo).append("* has been cancelled.\n");
        sb.append("Any reserved inventory has been released. If this was unexpected, please contact us at 94421 90934.\n");
        sb.append("==============================================================================\n");

        log.info(sb.toString());
    }

    @Override
    public void notifyPaymentReportedStoreAlert(Order order) {
        String storePhone = props.whatsapp().storeAlertPhone();
        String ref = order.getUpiReference() != null && !order.getUpiReference().isBlank()
                ? order.getUpiReference()
                : "Not provided";
        StringBuilder sb = new StringBuilder();
        sb.append("\n==================== [WHATSAPP DISPATCH: PAYMENT REPORTED (STORE DESK)] ====================\n");
        sb.append("To Store Desk: +").append(storePhone).append("\n");
        sb.append("--------------------------------------------------------------------------------------------\n");
        sb.append("💰 *UPI PAYMENT REPORTED* - ").append(order.getOrderRef()).append("\n");
        sb.append("*Customer:* ").append(order.getBuyerName()).append(" (").append(order.getBuyerPhone()).append(")\n");
        sb.append("*Amount:* ₹").append(order.getGrandTotal()).append("\n");
        sb.append("*UPI Ref / UTR:* ").append(ref).append("\n\n");
        sb.append("👉 Verify credit in UPI app and click *Mark Paid* in Admin Orders.\n");
        sb.append("============================================================================================\n");
        log.info(sb.toString());
    }

    @Override
    public void notifyOrderPaidCustomer(Order order) {
        if (!order.isWhatsappOptIn()) {
            return;
        }
        String targetPhone = getCustomerWhatsAppNumber(order);
        StringBuilder sb = new StringBuilder();
        sb.append("\n==================== [WHATSAPP DISPATCH: PAYMENT RECEIVED] ====================\n");
        sb.append("To: +91 ").append(targetPhone).append("\n");
        sb.append("------------------------------------------------------------------------------\n");
        sb.append("Dear ").append(order.getBuyerName()).append(",\n\n");
        sb.append("✅ Payment of *₹").append(order.getGrandTotal()).append("* received for order *")
          .append(order.getOrderRef()).append("* (Invoice *#").append(docRef(order)).append("*)!\n");
        sb.append("Thank you for your payment — Balaji Electricals, Kalangani.\n");
        sb.append("==============================================================================\n");
        log.info(sb.toString());
    }

    @Override
    public void notifyOrderRefundedCustomer(Order order) {
        if (!order.isWhatsappOptIn()) {
            return;
        }
        String targetPhone = getCustomerWhatsAppNumber(order);
        var amount = order.getPaidAmount() != null ? order.getPaidAmount() : order.getGrandTotal();
        String refText = order.getRefundReference() != null ? order.getRefundReference() : "N/A";
        StringBuilder sb = new StringBuilder();
        sb.append("\n==================== [WHATSAPP DISPATCH: REFUND PROCESSED] ====================\n");
        sb.append("To: +91 ").append(targetPhone).append("\n");
        sb.append("------------------------------------------------------------------------------\n");
        sb.append("Dear ").append(order.getBuyerName()).append(",\n\n");
        sb.append("💸 Your refund of *₹").append(amount).append("* for cancelled order *")
          .append(docRef(order)).append("* has been processed.\n");
        sb.append("• *Refund Reference / UTR:* ").append(refText).append("\n\n");
        sb.append("Please allow standard bank/UPI processing time if it is not visible yet. For queries, call 94421 90934.\n");
        sb.append("==============================================================================\n");
        log.info(sb.toString());
    }

    private static String docRef(Order order) {
        return order.getInvoiceNumber() != null ? order.getInvoiceNumber() : order.getOrderRef();
    }

    @Override
    public void notifyBookingCustomer(ElectricianBooking booking) {
        StringBuilder sb = new StringBuilder();
        sb.append("\n==================== [WHATSAPP DISPATCH: BOOKING CONFIRMED (CUSTOMER)] ====================\n");
        sb.append("To: +91 ").append(booking.getCustomerPhone()).append("\n");
        sb.append("------------------------------------------------------------------------------------------\n");
        sb.append("Hello ").append(booking.getCustomerName()).append(",\n\n");
        sb.append("⚡ Your Electrician Service request has been registered!\n");
        sb.append("• *Booking Ref:* ").append(booking.getBookingRef()).append("\n");
        sb.append("• *Service:* ").append(booking.getServiceTitle()).append("\n");
        sb.append("• *Preferred Time:* ").append(booking.getPreferredTime()).append("\n");
        sb.append("• *Site Address:* ").append(booking.getCustomerAddress()).append("\n\n");
        sb.append("Our certified technician will arrive with testing tools and genuine spare parts.\n");
        sb.append("Emergency Support Desk: 94421 90934 (Balaji Electricals)\n");
        sb.append("==========================================================================================\n");

        log.info(sb.toString());
    }

    @Override
    public void notifyBookingStoreAlert(ElectricianBooking booking) {
        String storePhone = props.whatsapp().storeAlertPhone();
        StringBuilder sb = new StringBuilder();
        sb.append("\n==================== [WHATSAPP DISPATCH: BOOKING ALERT (STORE DESK)] ====================\n");
        sb.append("To Store Desk: +").append(storePhone).append("\n");
        sb.append("----------------------------------------------------------------------------------------\n");
        sb.append("⚡ *NEW TECHNICIAN SERVICE REQUEST* - Ref: ").append(booking.getBookingRef()).append("\n\n");
        sb.append("*Customer:* ").append(booking.getCustomerName()).append(" (Phone: ").append(booking.getCustomerPhone()).append(")\n");
        sb.append("*Service:* ").append(booking.getServiceTitle()).append("\n");
        sb.append("*Requested Time:* ").append(booking.getPreferredTime()).append("\n");
        sb.append("*Address:* ").append(booking.getCustomerAddress()).append("\n");
        if (booking.getNotes() != null && !booking.getNotes().isBlank()) {
            sb.append("*Customer Note:* ").append(booking.getNotes()).append("\n");
        }
        sb.append("\n👉 Assign electrician from Kalangani store technician pool.\n");
        sb.append("========================================================================================\n");

        log.info(sb.toString());
    }

    private String getCustomerWhatsAppNumber(Order order) {
        if (order.getWhatsappPhone() != null && !order.getWhatsappPhone().isBlank()) {
            return order.getWhatsappPhone();
        }
        return order.getBuyerPhone();
    }

    private String savePdfToDisk(String invoiceNumber, byte[] pdfBytes) {
        try {
            String safeInv = invoiceNumber.replace("/", "_").replace("\\", "_");
            Path dir = Paths.get(System.getProperty("java.io.tmpdir"), "balaji-invoices");
            Files.createDirectories(dir);
            File file = dir.resolve("Invoice_" + safeInv + ".pdf").toFile();
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(pdfBytes);
            }
            return file.getAbsolutePath();
        } catch (Exception e) {
            log.warn("Could not write PDF to disk for mock inspection: {}", e.getMessage());
            return "[PDF " + pdfBytes.length + " bytes generated]";
        }
    }
}

