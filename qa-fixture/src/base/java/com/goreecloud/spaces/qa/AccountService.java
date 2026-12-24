package com.goreecloud.spaces.qa;

import android.accounts.AbstractAccountAuthenticator;
import android.accounts.Account;
import android.accounts.AccountAuthenticatorResponse;
import android.accounts.AccountManager;
import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;

/** Adds one made-up account as soon as Android asks. It has no password and connects to nothing. */
public final class AccountService extends Service {
    @Override public IBinder onBind(Intent intent) {
        return new AbstractAccountAuthenticator(this) {
            @Override public Bundle addAccount(AccountAuthenticatorResponse r, String type, String tokenType, String[] features, Bundle options) {
                AccountManager.get(AccountService.this).addAccountExplicitly(new Account("work@example.test", type), null, null);
                Bundle done = new Bundle();
                done.putString(AccountManager.KEY_ACCOUNT_NAME, "work@example.test");
                done.putString(AccountManager.KEY_ACCOUNT_TYPE, type);
                return done;
            }
            @Override public Bundle editProperties(AccountAuthenticatorResponse r, String type) { return null; }
            @Override public Bundle confirmCredentials(AccountAuthenticatorResponse r, Account a, Bundle o) { return null; }
            @Override public Bundle getAuthToken(AccountAuthenticatorResponse r, Account a, String t, Bundle o) { return null; }
            @Override public String getAuthTokenLabel(String t) { return null; }
            @Override public Bundle updateCredentials(AccountAuthenticatorResponse r, Account a, String t, Bundle o) { return null; }
            @Override public Bundle hasFeatures(AccountAuthenticatorResponse r, Account a, String[] f) { return null; }
        }.getIBinder();
    }
}
