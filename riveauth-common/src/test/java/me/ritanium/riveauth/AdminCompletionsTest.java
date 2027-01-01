package me.ritanium.riveauth;

import me.ritanium.riveauth.command.AdminCompletions;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminCompletionsTest {
    private static final List<String> PLAYERS = List.of("Steve", "Alex");
    private static final List<String> SERVERS = List.of("auth", "lobby");

    @Test
    void secondArgumentListsPlayersAndNestedSubcommands() {
        List<String> info = AdminCompletions.velocity(new String[]{"info", ""}, sub -> true, PLAYERS, SERVERS);
        assertEquals(PLAYERS, info);

        List<String> session = AdminCompletions.velocity(new String[]{"session", ""}, sub -> true, PLAYERS, SERVERS);
        assertTrue(session.containsAll(List.of("info", "remove", "clearall", "list", "cleanup")));

        List<String> sessionInfo = AdminCompletions.velocity(
                new String[]{"session", "info", "A"}, sub -> true, PLAYERS, SERVERS);
        assertEquals(List.of("Alex"), sessionInfo);

        List<String> resolve = AdminCompletions.velocity(
                new String[]{"conflict", "resolve", "Steve", ""}, sub -> true, PLAYERS, SERVERS);
        assertTrue(resolve.containsAll(List.of("keep", "rename", "release", "reserve", "deny")));

        List<String> servers = AdminCompletions.velocity(
                new String[]{"setauthserver", "l"}, sub -> true, PLAYERS, SERVERS);
        assertEquals(List.of("lobby"), servers);
    }

    @Test
    void firstArgumentHonoursPermissionsAndPaperHasNoNestedPlayerArgs() {
        List<String> allowed = AdminCompletions.velocity(
                new String[]{""}, sub -> sub.equals("help") || sub.equals("info"), PLAYERS, SERVERS);
        assertEquals(List.of("help", "info"), allowed);

        List<String> hidden = AdminCompletions.velocity(
                new String[]{"info", ""}, sub -> false, PLAYERS, SERVERS);
        assertTrue(hidden.isEmpty());

        List<String> paper = AdminCompletions.paper(new String[]{"set"}, sub -> true);
        assertTrue(paper.contains("setup"));
        assertTrue(paper.contains("setspawn"));
        assertFalse(paper.contains("info"));
        assertTrue(AdminCompletions.paper(new String[]{"setup", ""}, sub -> true).isEmpty());
    }
}
