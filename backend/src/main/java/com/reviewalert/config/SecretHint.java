package com.reviewalert.config;

/** How to make a secret. Used in the startup messages. */
final class SecretHint {

    static final String HOW_TO_MAKE_ONE = "Make one in PowerShell with: "
            + "$b = New-Object byte[] 48; "
            + "[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); "
            + "($b | ForEach-Object { $_.ToString(\"x2\") }) -join \"\"";

    private SecretHint() {
    }
}
