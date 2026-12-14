package com.foodwaste.foodwaste.security;

/**
 * Extra information about HOW an account was registered
 * (collected by the controller from the HTTP request).
 */
public record RegistrationSignals(String ip, boolean honeypotFilled, Long formMillis) {

    public static final RegistrationSignals EMPTY = new RegistrationSignals(null, false, null);

    public static RegistrationSignals from(String ip, String honeypotHeader, String formTimeHeader) {
        boolean honeypot = honeypotHeader != null && !honeypotHeader.isBlank();
        Long millis = null;
        if (formTimeHeader != null) {
            try {
                millis = Long.parseLong(formTimeHeader.trim());
            } catch (NumberFormatException ignored) {
                millis = null;
            }
        }
        return new RegistrationSignals(ip, honeypot, millis);
    }

    public boolean isLoopbackIp() {
        return ip == null
                || ip.equals("127.0.0.1")
                || ip.equals("::1")
                || ip.equals("0:0:0:0:0:0:0:1");
    }
}
