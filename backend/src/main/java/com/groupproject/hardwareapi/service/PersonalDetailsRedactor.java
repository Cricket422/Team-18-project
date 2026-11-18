package com.groupproject.hardwareapi.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Blanks the obvious personal details in free text, for feedback from an account that has been deleted:
 * <ul>
 *   <li>email addresses: {@code [email removed]}</li>
 *   <li>the person's own name, and each word of it that's 3 letters or longer: {@code [name removed]}</li>
 *   <li>phone numbers (10 to 13 digits, spaces, dashes, brackets and a leading + allowed): {@code [phone removed]}</li>
 *   <li>UK postcodes: {@code [postcode removed]}</li>
 * </ul>
 * This can't find everything (another person's name, an address written out in words), so feedback it has been run
 * on is also marked for an admin to check by hand. Text is never sent anywhere else to be checked, such as an AI
 * service, because that would mean handing the personal data to another company.
 */
public final class PersonalDetailsRedactor {

    public static final String EMAIL = "[email removed]";
    public static final String NAME = "[name removed]";
    public static final String PHONE = "[phone removed]";
    public static final String POSTCODE = "[postcode removed]";

    private static final Pattern EMAILS = Pattern.compile("[\\w.+%-]+@[\\w-]+(\\.[\\w-]+)+");

    /** A run of digits with separators; only counted as a phone number if it has 10 to 13 digits. */
    private static final Pattern PHONES = Pattern.compile("(?<![\\w+])\\+?\\(?\\d[\\d ()-]{8,20}\\d(?!\\w)");

    /** Outward code (e.g. G4, EH12, SW1A), optional space, inward code (e.g. 0BA). */
    private static final Pattern POSTCODES = Pattern.compile(
            "\\b[A-Z]{1,2}\\d[A-Z\\d]?\\s?\\d[A-Z]{2}\\b", Pattern.CASE_INSENSITIVE);

    private PersonalDetailsRedactor() {
    }

    /**
     * The text with the details above blanked, then shortened to {@code maxLength} if blanking made it longer.
     *
     * @param names  the person's names (e.g. their display name); empty or null entries are ignored
     * @param emails the person's email addresses, blanked even if written oddly enough to dodge the email pattern
     */
    public static String redact(String text, List<String> names, List<String> emails, int maxLength) {
        if (text == null) {
            return null;
        }
        String result = text;
        for (String email : emails) {
            result = replaceWord(result, email, EMAIL);
        }
        result = EMAILS.matcher(result).replaceAll(EMAIL);
        for (String name : nameVariants(names)) {
            result = replaceWord(result, name, NAME);
        }
        result = replacePhones(result);
        result = POSTCODES.matcher(result).replaceAll(POSTCODE);
        return result.length() <= maxLength ? result : result.substring(0, maxLength - 1) + "…";
    }

    /** Each full name, then each word of it with at least 3 letters, longest first (so "Sam Smith" goes before "Sam"). */
    static List<String> nameVariants(List<String> names) {
        Set<String> variants = new LinkedHashSet<>();
        for (String name : names) {
            if (name == null || name.isBlank()) {
                continue;
            }
            variants.add(name.trim());
            for (String word : name.trim().split("[\\s\\-]+")) {
                if (word.codePointCount(0, word.length()) >= 3) {
                    variants.add(word);
                }
            }
        }
        List<String> sorted = new ArrayList<>(variants);
        sorted.sort(Comparator.comparingInt(String::length).reversed());
        return sorted;
    }

    /** Replaces {@code word} wherever it appears as a whole word, ignoring case. */
    private static String replaceWord(String text, String word, String replacement) {
        if (word == null || word.isBlank()) {
            return text;
        }
        Pattern p = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(word.trim()) + "(?![\\p{L}\\p{N}])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        return p.matcher(text).replaceAll(Matcher.quoteReplacement(replacement));
    }

    private static String replacePhones(String text) {
        Matcher m = PHONES.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            long digits = m.group().chars().filter(Character::isDigit).count();
            m.appendReplacement(sb, Matcher.quoteReplacement(digits >= 10 && digits <= 13 ? PHONE : m.group()));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
