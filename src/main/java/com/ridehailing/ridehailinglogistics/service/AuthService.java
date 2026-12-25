package com.ridehailing.ridehailinglogistics.service;

import com.ridehailing.ridehailinglogistics.dto.auth.*;
import com.ridehailing.ridehailinglogistics.entity.EmailVerification;
import com.ridehailing.ridehailinglogistics.entity.User;
import com.ridehailing.ridehailinglogistics.exception.BadRequestException;
import com.ridehailing.ridehailinglogistics.exception.ForbiddenException;
import com.ridehailing.ridehailinglogistics.exception.NotFoundException;
import com.ridehailing.ridehailinglogistics.exception.UnauthorizedException;
import com.ridehailing.ridehailinglogistics.repository.EmailVerificationRepository;
import com.ridehailing.ridehailinglogistics.repository.UserRepository;
import com.ridehailing.ridehailinglogistics.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepo;
    private final EmailVerificationRepository verifyRepo;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;
    private final JwtService jwtService;

    private static final int OTP_EXPIRE_MINUTES = 2; // 2 phút theo kịch bản

    @Transactional
    public void register(RegisterRequest req) {
        validateFullName(req.getFullName());
        validatePhone(req.getPhone());
        validateGmail(req.getEmail());

        if (req.getPassword() == null || req.getPassword().length() < 6) {
            throw new BadRequestException("Mật khẩu phải có ít nhất 6 ký tự");
        }
        if (!req.getPassword().equals(req.getConfirmPassword())) {
            throw new BadRequestException("Mật khẩu và xác thực mật khẩu không giống nhau. Vui lòng nhập lại.");
        }

        String email = req.getEmail().trim().toLowerCase();
        String phone = req.getPhone().trim();

        if (userRepo.existsByEmail(email)) {
            throw new BadRequestException("Gmail này đã được đăng ký. Vui lòng dùng Gmail khác.");
        }
        if (userRepo.existsByPhone(phone)) {
            throw new BadRequestException("Số điện thoại này đã được đăng ký");
        }

        // Tự sinh username duy nhất từ phần trước @ của Gmail
        String baseUsername = email.split("@")[0];
        String username = baseUsername;
        int idx = 1;
        while (userRepo.existsByUsername(username)) {
            username = baseUsername + idx++;
        }

        String role = (req.getRole() != null && !req.getRole().isBlank())
                ? req.getRole().toUpperCase() : "CUSTOMER";

        User user = User.builder()
                .email(email)
                .username(username)
                .passwordHash(passwordEncoder.encode(req.getPassword()))
                .fullName(req.getFullName().trim())
                .phone(phone)
                .role(role)
                .authProvider("LOCAL")
                .emailVerified(false)
                .status("PENDING_VERIFY")
                .build();
        userRepo.save(user);

        // Tạo OTP 6 số, hết hạn sau 2 phút
        String otp = generateOtp();
        EmailVerification ev = EmailVerification.builder()
                .email(email)
                .code(otp)
                .type("REGISTER")
                .expiresAt(LocalDateTime.now().plusMinutes(OTP_EXPIRE_MINUTES))
                .used(false)
                .build();
        verifyRepo.save(ev);

        mailService.sendRegisterOtp(email, req.getFullName().trim(), otp);
    }

    @Transactional
    public void resendRegisterOtp(ResendOtpRequest req) {
        String email = req.getEmail().trim().toLowerCase();
        User user = userRepo.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản với Gmail này"));
        if (Boolean.TRUE.equals(user.getEmailVerified())) {
            throw new BadRequestException("Tài khoản này đã được xác thực Gmail rồi");
        }

        // Hủy các mã cũ chưa dùng
        List<EmailVerification> oldList = verifyRepo.findAllByEmailAndUsedFalse(email);
        for (EmailVerification old : oldList) {
            old.setUsed(true);
            verifyRepo.save(old);
        }

        String otp = generateOtp();
        EmailVerification ev = EmailVerification.builder()
                .email(email)
                .code(otp)
                .type("REGISTER")
                .expiresAt(LocalDateTime.now().plusMinutes(OTP_EXPIRE_MINUTES))
                .used(false)
                .build();
        verifyRepo.save(ev);

        mailService.sendRegisterOtp(email, user.getFullName(), otp);
    }

    @Transactional
    public void verifyEmail(VerifyEmailRequest req) {
        String email = req.getEmail().trim().toLowerCase();
        EmailVerification ev = verifyRepo
                .findTopByEmailAndCodeAndUsedFalseAndExpiresAtAfterOrderByIdDesc(
                        email, req.getCode().trim(), LocalDateTime.now())
                .orElseThrow(() -> new BadRequestException(
                        "Mã xác thực không đúng hoặc đã hết hạn (quá 2 phút). Vui lòng bấm 'Lấy lại mã xác thực'."));

        ev.setUsed(true);
        verifyRepo.save(ev);

        User user = userRepo.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng"));
        user.setEmailVerified(true);
        user.setStatus("ACTIVE");
        userRepo.save(user);
    }

    public AuthResponse login(LoginRequest req) {
        String identifier = (req.getEmail() != null && !req.getEmail().isBlank())
                ? req.getEmail().trim()
                : (req.getUsername() != null ? req.getUsername().trim() : "");
        if (identifier.isBlank() || req.getPassword() == null) {
            throw new BadRequestException("Vui lòng nhập Gmail và mật khẩu");
        }

        // Ưu tiên tìm theo Gmail (email), sau đó fallback theo username
        User user = userRepo.findByEmail(identifier.toLowerCase())
                .or(() -> userRepo.findByUsername(identifier))
                .orElseThrow(() -> new UnauthorizedException("Sai Gmail hoặc mật khẩu"));

        if (user.getPasswordHash() == null || !passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            throw new UnauthorizedException("Sai Gmail hoặc mật khẩu");
        }
        if (!Boolean.TRUE.equals(user.getEmailVerified())) {
            throw new ForbiddenException("Vui lòng xác thực Gmail trước khi đăng nhập");
        }
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new ForbiddenException("Tài khoản chưa ở trạng thái ACTIVE");
        }

        String token = jwtService.generateToken(user.getId(), user.getUsername(), user.getRole());
        return new AuthResponse(token, user.getId(), user.getUsername(), user.getEmail(), user.getRole());
    }

    @Transactional
    public AuthResponse loginWithGoogle(GoogleLoginRequest req) {
        if (req.getEmail() == null || req.getEmail().isBlank()) {
            throw new BadRequestException("Thiếu email Google");
        }
        String email = req.getEmail().trim().toLowerCase();
        User user = userRepo.findByEmail(email).orElseGet(() -> {
            String baseUsername = email.split("@")[0];
            String username = baseUsername;
            int idx = 1;
            while (userRepo.existsByUsername(username)) {
                username = baseUsername + idx++;
            }
            User u = User.builder()
                    .email(email)
                    .username(username)
                    .fullName(req.getFullName() != null ? req.getFullName() : username)
                    .googleId(req.getGoogleId())
                    .authProvider("GOOGLE")
                    .emailVerified(true)
                    .status("ACTIVE")
                    .role("CUSTOMER")
                    .build();
            return userRepo.save(u);
        });

        user.setEmailVerified(true);
        user.setStatus("ACTIVE");
        if (req.getGoogleId() != null) user.setGoogleId(req.getGoogleId());
        userRepo.save(user);

        String token = jwtService.generateToken(user.getId(), user.getUsername(), user.getRole());
        return new AuthResponse(token, user.getId(), user.getUsername(), user.getEmail(), user.getRole());
    }

    // ================= VALIDATION HELPERS =================

    private void validateFullName(String fullName) {
        if (fullName == null || fullName.trim().isBlank()) {
            throw new BadRequestException("Họ và tên không được để trống");
        }
        String trimmed = fullName.trim().replaceAll("\\s+", " ");
        String[] words = trimmed.split(" ");
        if (words.length < 2) {
            throw new BadRequestException("Họ và tên phải có ít nhất 2 từ (có dấu cách)");
        }
        for (String w : words) {
            if (w.isEmpty() || !Character.isUpperCase(w.charAt(0))) {
                throw new BadRequestException("Họ và tên phải viết hoa chữ cái đầu mỗi từ (VD: Nguyễn Văn An)");
            }
        }
    }

    private void validatePhone(String phone) {
        if (phone == null || !phone.trim().matches("^\\d{10}$")) {
            throw new BadRequestException("Số điện thoại phải gồm đúng 10 chữ số");
        }
    }

    private void validateGmail(String email) {
        if (email == null || !email.trim().toLowerCase().matches("^[a-z0-9._%+-]+@gmail\\.com$")) {
            throw new BadRequestException("Vui lòng nhập đúng địa chỉ Gmail (@gmail.com)");
        }
    }

    private String generateOtp() {
        return String.format("%06d", new SecureRandom().nextInt(999999));
    }
}