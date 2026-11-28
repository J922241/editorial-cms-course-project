package edu.course.cms.service;

import edu.course.cms.store.AccountMapper;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static edu.course.cms.service.Rules.require;
import static org.springframework.http.HttpStatus.*;

@Service
public class AccountService {
    private static final int ITERATIONS = 600_000;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final AccountMapper accounts;
    private final String fakeHash;

    public AccountService(AccountMapper accounts) {
        this.accounts = accounts;
        this.fakeHash = encode("local-placeholder-for-constant-work");
    }

    @Transactional
    public long register(String username,String displayName,String password) {
        String name = username(username);
        require(password != null && password.length() >= 10 && password.length() <= 120,
                BAD_REQUEST,"密码须为 10 至 120 个字符");
        String display = Rules.text(displayName,40,"显示名称");
        long id = accounts.nextStaff();
        accounts.addStaff(id,display);
        accounts.addAccount(id,name,encode(password));
        accounts.assignEditor(id);
        return id;
    }

    public long login(String username,String password) {
        String name = username(username);
        require(password != null && password.length() <= 120,BAD_REQUEST,"密码无效");
        var row = accounts.credential(name);
        String hash = row == null ? fakeHash : row.secretHash();
        boolean matches = matches(password, hash);
        require(matches && row != null,UNAUTHORIZED,"用户名或密码错误");
        return row.staffId();
    }

    @Transactional
    public void initializeLocalOperators(String password) {
        require(password != null && password.length() >= 10 && password.length() <= 120,
                BAD_REQUEST,"CMS 初始口令须为 10 至 120 个字符");
        addLocalAccount(1, "supervisor",password);
        addLocalAccount(2, "editor",password);
        addLocalAccount(3, "reviewer",password);
    }

    private void addLocalAccount(long id,String name,String password) {
        if (accounts.hasAccount(id) == 0) accounts.addAccount(id,name,encode(password));
    }

    private static String username(String raw) {
        String name = raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
        require(name.matches("[a-z0-9][a-z0-9_.-]{2,29}"),BAD_REQUEST,"用户名须为 3 至 30 位字母、数字或 ._-");
        return name;
    }

    private static String encode(String password) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt)+":"+Base64.getEncoder().encodeToString(derive(password,salt));
    }

    private static boolean matches(String password,String encoded) {
        String[] parts = encoded.split(":",2);
        byte[] expected = Base64.getDecoder().decode(parts[1]);
        return MessageDigest.isEqual(expected,derive(password,Base64.getDecoder().decode(parts[0])));
    }

    private static byte[] derive(String password,byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(),salt,ITERATIONS,256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("无法执行口令校验",exception);
        } finally {
            spec.clearPassword();
        }
    }
}
