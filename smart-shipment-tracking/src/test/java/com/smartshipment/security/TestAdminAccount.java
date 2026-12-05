package com.smartshipment.security;

public final class TestAdminAccount {
    private TestAdminAccount() {
    }

    public static void seed(AdminAccountRepository accounts) {
        accounts.saveAndFlush(new AdminAccount("e2e-admin", AdminPasswords.encoder().encode("test-admin-password")));
    }
}
