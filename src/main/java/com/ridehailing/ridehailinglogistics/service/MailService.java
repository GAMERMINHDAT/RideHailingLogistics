package com.ridehailing.ridehailinglogistics.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String fromEmail;

    @Async
    public void sendRegisterOtp(String toEmail, String fullName, String otp) {
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(fromEmail);
        msg.setTo(toEmail);
        msg.setSubject("[RideHailing] Mã xác thực đăng ký tài khoản");
        msg.setText("Xin chào " + fullName + ",\n\n"
                + "Mã xác thực đăng ký tài khoản của bạn là: " + otp + "\n"
                + "Mã có hiệu lực trong 2 phút. Nếu hết hạn, hãy bấm 'Lấy lại mã xác thực'.\n\n"
                + "Nếu bạn không thực hiện đăng ký, vui lòng bỏ qua email này.");
        mailSender.send(msg);
    }

    @Async
    public void sendPaymentOtp(String toEmail, String tripId, String provider, Double amount, String otp) {
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(fromEmail);
        msg.setTo(toEmail);
        msg.setSubject("[RideHailing] Mã OTP thanh toán chuyến " + tripId);
        msg.setText("Bạn đang thanh toán chuyến " + tripId + "\n"
                + "Phương thức: " + provider + "\n"
                + "Số tiền: " + String.format("%,.0f", amount) + " VND\n"
                + "Mã OTP thanh toán: " + otp + "\n"
                + "Mã có hiệu lực trong 2 phút. Nếu hết hạn, vui lòng bấm 'Lấy lại mã xác thực'.");
        mailSender.send(msg);
    }

    @Async
    public void sendTopupOtp(String toEmail, String topupId, String provider, Double amount, String otp) {
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(fromEmail);
        msg.setTo(toEmail);
        msg.setSubject("[RideHailing] Mã OTP nạp tiền vào ví ảo");
        msg.setText("Bạn đang nạp " + String.format("%,.0f", amount) + " VND vào ví ảo qua " + provider + ".\n"
                + "Mã giao dịch: " + topupId + "\n"
                + "Mã OTP xác nhận nạp tiền: " + otp + "\n"
                + "Mã có hiệu lực trong 5 phút.");
        mailSender.send(msg);
    }
}