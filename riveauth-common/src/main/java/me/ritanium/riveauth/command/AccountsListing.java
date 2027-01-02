package me.ritanium.riveauth.command;

import me.ritanium.riveauth.config.Messages;
import me.ritanium.riveauth.database.model.AccountRecord;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Builds one {@code /ra accounts} chat message from the header, each account
 * line, and the footer.
 */
public final class AccountsListing {
    private AccountsListing() {
    }

    public static List<String> lines(
            Messages messages,
            Map<String, String> pageValues,
            List<AccountRecord> accounts,
            Function<AccountRecord, Map<String, String>> lineValues
    ) {
        List<String> lines = new ArrayList<>();
        lines.addAll(messages.resolvedLines("admin.accounts-header", pageValues));
        if (accounts != null) {
            for (AccountRecord record : accounts) {
                Map<String, String> values = lineValues == null
                        ? defaultLineValues(record)
                        : lineValues.apply(record);
                lines.addAll(messages.resolvedLines("admin.account-line", values));
            }
        }
        lines.addAll(messages.resolvedLines("admin.accounts-footer", pageValues));
        return lines;
    }

    public static Map<String, String> pageValues(int page, int pages, int total) {
        Map<String, String> values = new HashMap<>();
        values.put("page", String.valueOf(page));
        values.put("pages", String.valueOf(pages));
        values.put("total", String.valueOf(total));
        values.put("remaining", String.valueOf(pages));
        values.put("attempts", String.valueOf(total));
        return values;
    }

    private static Map<String, String> defaultLineValues(AccountRecord record) {
        Map<String, String> values = new HashMap<>();
        values.put("username", record.username());
        values.put("displayname", record.username());
        values.put("account_type", record.type().name());
        values.put("id", String.valueOf(record.id()));
        values.put("reason", String.valueOf(record.id()));
        return values;
    }
}
