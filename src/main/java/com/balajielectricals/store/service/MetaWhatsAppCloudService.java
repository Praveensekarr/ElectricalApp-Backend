package com.balajielectricals.store.service;

import com.balajielectricals.store.config.AppProperties;
import com.balajielectricals.store.domain.ElectricianBooking;
import com.balajielectricals.store.domain.Order;
import com.balajielectricals.store.domain.PaymentMethod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.format.DateTimeFormatter;
import java.util.Map;

@Service
@ConditionalOnProperty(name = "app.whatsapp.provider", havingValue = "meta")
public class MetaWhatsAppCloudService implements WhatsAppNotificationService {

    private static final Logger log = LoggerFactory.getLogger(MetaWhatsAppCloudService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd-MMM-yyyy");

    private final AppProperties props;
    private final RestClient restClient;

    public MetaWhatsAppCloudService(AppProperties props) {
        this.props = props;
        this.restClient = RestClient.builder()
                .baseUrl("https://graph.facebook.com/" + props.whatsapp().apiVersion())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.whatsapp().token())
                .build();
        log.info("Initialized MetaWhatsAppCloudService using phone-number-id: {}", props.whatsapp().phoneNumberId());
    }

    @Override
    public void notifyOrderPlacedCustomer(Order order) {
        if (!order.isWhatsappOptIn()) return;
        String phone = formatInternationalPhone(order.getWhatsappPhone() != null ? order.getWhatsappPhone() : order.getBuyerPhone());
        boolean isCash = order.getPaymentMethod() == PaymentMethod.CASH_AT_STORE;

        StringBuilder text = new StringBuilder();
        text.append("Hello ").append(order.getBuyerName()).append("! Thank you for ordering from *Balaji Electricals*.\n\n");
        text.append("We have received your order *").append(order.getOrderRef()).append("* (₹").append(order.getGrandTotal()).append(").\n");
        if (isCash) {
            text.append("Payment Method: *Pay at Store / Cash*. Our team will confirm your order shortly.\n");
        } else {
            text.append("Status: *Awaiting your UPI payment*. Your official GST invoice & delivery ETA will be sent once payment is verified.\n");
        }
        String baseUrl = (props.frontendBaseUrl() == null || props.frontendBaseUrl().isBlank()
                ? "http://localhost:5173"
                : props.frontendBaseUrl()).replaceAll("/+$", "");
        text.append("Track, pay or cancel: ").append(baseUrl)
            .append("/?order=").append(order.getId())
            .append("&t=").append(order.getPublicToken());

        sendTextMessage(phone, text.toString());
    }

    @Override
    public void notifyOrderPlacedStoreAlert(Order order) {
        String phone = formatInternationalPhone(props.whatsapp().storeAlertPhone());
        String text = "🚨 *NEW ORDER* - " + order.getOrderRef() + "\n" +
                "Customer: " + order.getBuyerName() + " (" + order.getBuyerPhone() + ")\n" +
                "Total: ₹" + order.getGrandTotal() + " (" + order.getItems().size() + " items)\n" +
                "Payment: " + order.getPaymentMethod() + " (awaiting payment/confirmation)\n" +
                "Fulfillment: " + order.getFulfillment();
        sendTextMessage(phone, text);
    }

    @Override
    public void notifyOrderConfirmedCustomer(Order order, byte[] invoicePdf) {
        if (!order.isWhatsappOptIn()) return;
        String phone = formatInternationalPhone(order.getWhatsappPhone() != null ? order.getWhatsappPhone() : order.getBuyerPhone());

        // 1. Upload PDF media
        String mediaId = uploadPdfMedia(order.getInvoiceNumber(), invoicePdf);

        // 2. Caption
        StringBuilder caption = new StringBuilder();
        caption.append("✅ Order *#").append(order.getInvoiceNumber()).append("* is *CONFIRMED* by Balaji Electricals.\n\n");
        caption.append("• Taxable Value: ₹").append(order.getTaxableValue()).append("\n");
        if (order.getIgst().signum() > 0) {
            caption.append("• IGST (18%): ₹").append(order.getIgst()).append("\n");
        } else {
            caption.append("• CGST (9%): ₹").append(order.getCgst()).append("\n");
            caption.append("• SGST (9%): ₹").append(order.getSgst()).append("\n");
        }
        caption.append("• *Total Amount:* ₹").append(order.getGrandTotal()).append("\n");
        if (order.getEstimatedDeliveryTime() != null && !order.getEstimatedDeliveryTime().isBlank()) {
            caption.append("⏱ *Estimated Ready / Delivery:* ").append(order.getEstimatedDeliveryTime()).append("\n");
        }

        if (mediaId != null) {
            sendDocumentMessage(phone, mediaId, "Invoice_" + order.getInvoiceNumber().replace("/", "_") + ".pdf", caption.toString());
        } else {
            // fallback to text message if media upload failed
            sendTextMessage(phone, caption.toString());
        }
    }

    @Override
    public void notifyOrderDeliveredCustomer(Order order) {
        if (!order.isWhatsappOptIn()) return;
        String phone = formatInternationalPhone(order.getWhatsappPhone() != null ? order.getWhatsappPhone() : order.getBuyerPhone());

        StringBuilder text = new StringBuilder();
        text.append("📦 Dear ").append(order.getBuyerName()).append(",\n\n");
        text.append("Your order *#").append(order.getInvoiceNumber()).append("* (₹").append(order.getGrandTotal()).append(") has been *DELIVERED*!\n");
        if (order.getPaymentStatus() != null) {
            text.append("• Payment Status: *").append(order.getPaymentStatus()).append("*\n");
        }
        text.append("\nThank you for shopping with *Balaji Electricals, Kalangani*! If you need installation help or future electrical supplies, just reply here or call 94421 90934.");

        sendTextMessage(phone, text.toString());
    }

    @Override
    public void notifyOrderCancelledCustomer(Order order) {
        if (!order.isWhatsappOptIn()) return;
        String phone = formatInternationalPhone(order.getWhatsappPhone() != null ? order.getWhatsappPhone() : order.getBuyerPhone());
        String docNo = order.getInvoiceNumber() != null ? "#" + order.getInvoiceNumber() : order.getOrderRef();
        String text = "Dear " + order.getBuyerName() + ", your order " + docNo + " with Balaji Electricals has been cancelled. Any reserved stock has been released.";
        sendTextMessage(phone, text);
    }

    @Override
    public void notifyPaymentReportedStoreAlert(Order order) {
        String phone = formatInternationalPhone(props.whatsapp().storeAlertPhone());
        String ref = order.getUpiReference() != null && !order.getUpiReference().isBlank()
                ? order.getUpiReference()
                : "Customer clicked I've Paid";
        String text = "💰 *UPI PAYMENT REPORTED* - " + order.getOrderRef() + "\n" +
                "Customer: " + order.getBuyerName() + " (" + order.getBuyerPhone() + ")\n" +
                "Amount: ₹" + order.getGrandTotal() + "\n" +
                "UTR / Ref: " + ref + "\n" +
                "👉 Please verify in UPI app & click Mark Paid in Admin.";
        sendTextMessage(phone, text);
    }

    @Override
    public void notifyOrderPaidCustomer(Order order) {
        if (!order.isWhatsappOptIn()) return;
        String phone = formatInternationalPhone(order.getWhatsappPhone() != null ? order.getWhatsappPhone() : order.getBuyerPhone());
        String inv = order.getInvoiceNumber() != null ? order.getInvoiceNumber() : order.getOrderRef();
        String text = "✅ Dear " + order.getBuyerName() + ",\n\n" +
                "We have received your payment of *₹" + order.getGrandTotal() + "* for order *" +
                order.getOrderRef() + "* (Invoice *#" + inv + "*).\n" +
                "Thank you for choosing *Balaji Electricals, Kalangani*!";
        sendTextMessage(phone, text);
    }

    @Override
    public void notifyOrderRefundedCustomer(Order order) {
        if (!order.isWhatsappOptIn()) return;
        String phone = formatInternationalPhone(order.getWhatsappPhone() != null ? order.getWhatsappPhone() : order.getBuyerPhone());
        var amount = order.getPaidAmount() != null ? order.getPaidAmount() : order.getGrandTotal();
        String docNo = order.getInvoiceNumber() != null ? "#" + order.getInvoiceNumber() : order.getOrderRef();
        String refText = order.getRefundReference() != null ? order.getRefundReference() : "N/A";
        String text = "💸 Dear " + order.getBuyerName() + ",\n\n" +
                "Your refund of *₹" + amount + "* for cancelled order *" + docNo + "* has been processed.\n" +
                "• *Refund Reference / UTR:* " + refText + "\n\n" +
                "For any queries, reply here or call 94421 90934 — *Balaji Electricals, Kalangani*.";
        sendTextMessage(phone, text);
    }

    @Override
    public void notifyBookingCustomer(ElectricianBooking booking) {
        String phone = formatInternationalPhone(booking.getCustomerPhone());
        String text = "⚡ Hello " + booking.getCustomerName() + "! Your electrician service request has been registered.\n" +
                "• Booking Ref: *" + booking.getBookingRef() + "*\n" +
                "• Service: " + booking.getServiceTitle() + "\n" +
                "• Preferred Time: " + booking.getPreferredTime() + "\n" +
                "Our technician will contact you shortly from Kalangani store.";
        sendTextMessage(phone, text);
    }

    @Override
    public void notifyBookingStoreAlert(ElectricianBooking booking) {
        String phone = formatInternationalPhone(props.whatsapp().storeAlertPhone());
        String text = "⚡ *TECHNICIAN SERVICE REQUEST* - Ref: " + booking.getBookingRef() + "\n" +
                "Customer: " + booking.getCustomerName() + " (" + booking.getCustomerPhone() + ")\n" +
                "Service: " + booking.getServiceTitle() + "\n" +
                "Time: " + booking.getPreferredTime() + "\n" +
                "Address: " + booking.getCustomerAddress();
        sendTextMessage(phone, text);
    }

    private void sendTextMessage(String toPhone, String text) {
        try {
            Map<String, Object> body = Map.of(
                    "messaging_product", "whatsapp",
                    "recipient_type", "individual",
                    "to", toPhone,
                    "type", "text",
                    "text", Map.of("preview_url", false, "body", text)
            );

            restClient.post()
                    .uri("/" + props.whatsapp().phoneNumberId() + "/messages")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Sent WhatsApp text message to {}", toPhone);
        } catch (Exception e) {
            log.error("Failed to send WhatsApp text to {}: {}", toPhone, e.getMessage());
            throw new RuntimeException("WhatsApp API text dispatch failed: " + e.getMessage(), e);
        }
    }

    private void sendDocumentMessage(String toPhone, String mediaId, String filename, String caption) {
        try {
            Map<String, Object> body = Map.of(
                    "messaging_product", "whatsapp",
                    "recipient_type", "individual",
                    "to", toPhone,
                    "type", "document",
                    "document", Map.of(
                            "id", mediaId,
                            "filename", filename,
                            "caption", caption
                    )
            );

            restClient.post()
                    .uri("/" + props.whatsapp().phoneNumberId() + "/messages")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Sent WhatsApp document message ({}) to {}", filename, toPhone);
        } catch (Exception e) {
            log.error("Failed to send WhatsApp document to {}: {}", toPhone, e.getMessage());
            throw new RuntimeException("WhatsApp document dispatch failed: " + e.getMessage(), e);
        }
    }

    private String uploadPdfMedia(String invoiceNumber, byte[] pdfBytes) {
        try {
            MultiValueMap<String, Object> multipart = new LinkedMultiValueMap<>();
            multipart.add("messaging_product", "whatsapp");
            multipart.add("type", "application/pdf");

            ByteArrayResource fileResource = new ByteArrayResource(pdfBytes) {
                @Override
                public String getFilename() {
                    return "Invoice_" + invoiceNumber.replace("/", "_") + ".pdf";
                }
            };
            HttpHeaders fileHeaders = new HttpHeaders();
            fileHeaders.setContentType(MediaType.APPLICATION_PDF);
            multipart.add("file", new HttpEntity<>(fileResource, fileHeaders));

            ResponseEntity<Map> response = restClient.post()
                    .uri("/" + props.whatsapp().phoneNumberId() + "/media")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(multipart)
                    .retrieve()
                    .toEntity(Map.class);

            if (response.getBody() != null && response.getBody().containsKey("id")) {
                return (String) response.getBody().get("id");
            }
        } catch (Exception e) {
            log.warn("Meta media upload failed for invoice {}: {}", invoiceNumber, e.getMessage());
        }
        return null;
    }

    private String formatInternationalPhone(String phone) {
        if (phone == null) return "";
        String clean = phone.replaceAll("[^0-9]", "");
        if (clean.length() == 10) {
            return "91" + clean;
        }
        return clean;
    }
}

