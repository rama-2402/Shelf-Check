package app.nestkeep.inventory;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class Rules {
    private Rules() {}
    public static boolean validDate(String value) {
        try { return value != null && value.matches("\\d{4}-\\d{2}-\\d{2}") && LocalDate.parse(value).toString().equals(value); }
        catch (RuntimeException error) { return false; }
    }
    public static void validateParents(Map<String,String> parents) {
        if (parents.isEmpty() || !parents.containsValue(null)) throw new IllegalArgumentException("An inventory is required.");
        for (String id : parents.keySet()) {
            Set<String> visited = new HashSet<>(); String cursor = id;
            while (cursor != null) {
                if (!parents.containsKey(cursor)) throw new IllegalArgumentException("Missing parent location.");
                if (!visited.add(cursor)) throw new IllegalArgumentException("Locations cannot contain a cycle.");
                cursor = parents.get(cursor);
            }
        }
    }
    public static int reminderDays(String reminder) {
        return switch (reminder) { case "1 day before" -> 1; case "7 days before" -> 7; case "30 days before" -> 30; default -> 0; };
    }
}
