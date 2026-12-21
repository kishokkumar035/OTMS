package com.otms.attendance.security;

public final class PasswordPolicy {
    private PasswordPolicy() {}

    public static String validate(String password) {
        if (password == null || password.length() < 8) {
            return "Password must be at least 8 characters long.";
        }
        boolean hasUpper = password.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = password.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        boolean hasSpecial = password.chars().anyMatch(c -> !Character.isLetterOrDigit(c));
        if (!hasUpper || !hasLower || !hasDigit || !hasSpecial) {
            return "Password must contain uppercase, lowercase, a digit, and a special character.";
        }
        return null;
    }
}
