package economy_master;

import java.math.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.regex.*;

/** Minecraft-independent money logic. All currency values are BigDecimal. */
public final class Core {
    public enum Type { SALE, INCOME, PURCHASE, EXPENSE, INVESTMENT, REFUND_RECEIVED, REFUND_PAID, TRANSFER }
    public record Tx(String id, Instant time, Type type, BigDecimal amount, String item, String source) {
        public Tx {
            if (amount.signum() < 0) throw new IllegalArgumentException("negative amount");
        }
    }
    public record Summary(BigDecimal revenue, BigDecimal expenses, BigDecimal net, BigDecimal capital) {}

    private static final Pattern MONEY = Pattern.compile("\\$?((?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d+)?)([kmb])?", Pattern.CASE_INSENSITIVE);

    /** Accepts 1,234.50 / $5 / 1.2k. Anything ambiguous (e.g. 1.234,50) is rejected. */
    public static Optional<BigDecimal> money(String s) {
        Matcher m = MONEY.matcher(s.trim());
        if (!m.matches()) return Optional.empty();
        BigDecimal v = new BigDecimal(m.group(1).replace(",", ""));
        if (m.group(2) != null) v = v.scaleByPowerOfTen(switch (m.group(2).toLowerCase(Locale.ROOT)) { case "k" -> 3; case "m" -> 6; default -> 9; });
        return Optional.of(v);
    }

    /** Transfers are ignored. Investment capital is reported apart from operating profit. Refunds reverse their side. */
    public static Summary summarize(Collection<Tx> txs, Instant from, Instant to) {
        BigDecimal r = BigDecimal.ZERO, e = BigDecimal.ZERO, c = BigDecimal.ZERO;
        for (Tx t : txs) {
            if (t.time().isBefore(from) || !t.time().isBefore(to)) continue;
            BigDecimal a = t.amount();
            switch (t.type()) {
                case SALE, INCOME -> r = r.add(a);
                case PURCHASE, EXPENSE -> e = e.add(a);
                case REFUND_RECEIVED -> e = e.subtract(a);
                case REFUND_PAID -> r = r.subtract(a);
                case INVESTMENT -> c = c.add(a);
                case TRANSFER -> {}
            }
        }
        return new Summary(r, e, r.subtract(e), c);
    }

    private static Optional<BigDecimal> divide(BigDecimal a, BigDecimal b) {
        return b.signum() <= 0 ? Optional.empty() : Optional.of(a.divide(b, 2, RoundingMode.HALF_EVEN));
    }
    public static Optional<BigDecimal> roiPercent(BigDecimal net, BigDecimal capital) { return divide(net.multiply(BigDecimal.valueOf(100)), capital); }
    public static Optional<BigDecimal> paybackHours(BigDecimal capital, BigDecimal netPerHour) { return divide(capital, netPerHour); }

    /** null price or rate means unknown, never zero. */
    public record Item(String id, BigDecimal sellPrice, BigDecimal unitsPerHour, BigDecimal costPerHour, BigDecimal dailySellLimit) {}
    public record Rank(String id, BigDecimal profit, BigDecimal units) {}

    /** Best items for a time budget. Items are alternatives, not a combined plan. The sell limit caps units. */
    public static List<Rank> rank(List<Item> items, BigDecimal hours) {
        List<Rank> out = new ArrayList<>();
        for (Item i : items) {
            if (i.sellPrice() == null || i.unitsPerHour() == null || i.costPerHour() == null) continue;
            BigDecimal units = i.unitsPerHour().multiply(hours);
            if (i.dailySellLimit() != null) units = units.min(i.dailySellLimit());
            units = units.setScale(0, RoundingMode.DOWN);
            out.add(new Rank(i.id(), units.multiply(i.sellPrice()).subtract(i.costPerHour().multiply(hours)), units));
        }
        out.sort(Comparator.comparing(Rank::profit).reversed());
        return out;
    }

    public record Valuation(BigDecimal total, Set<String> unpriced) {}
    public static Valuation value(Map<String, Integer> inventory, Map<String, BigDecimal> sellPrices) {
        BigDecimal total = BigDecimal.ZERO;
        Set<String> unknown = new TreeSet<>();
        for (var x : inventory.entrySet()) {
            BigDecimal p = sellPrices.get(x.getKey());
            if (p == null) unknown.add(x.getKey());
            else total = total.add(p.multiply(BigDecimal.valueOf(x.getValue())));
        }
        return new Valuation(total, unknown);
    }

    /** Per-server rule. The regex must have a named group "amount" and may have "item". */
    public record Rule(Pattern pattern, Type type) {}
    public static final class Parser {
        private final List<Rule> rules;
        private final Map<String, Instant> seen = new HashMap<>();
        public Parser(List<Rule> rules) { this.rules = rules; }
        /** Whole-line match only. Identical lines within 1s count once. Ambiguous lines are ignored. */
        public Optional<Tx> parse(String line, Instant now) {
            List<Tx> hits = new ArrayList<>();
            for (Rule r : rules) {
                Matcher m = r.pattern().matcher(line);
                if (!m.matches()) continue;
                String item = r.pattern().namedGroups().containsKey("item") ? m.group("item") : "";
                money(m.group("amount")).ifPresent(a -> hits.add(new Tx(UUID.randomUUID().toString(), now, r.type(), a, item, "chat")));
            }
            if (hits.size() != 1) return Optional.empty();
            Instant last = seen.put(line, now);
            if (last != null && Duration.between(last, now).toMillis() < 1000) return Optional.empty();
            return Optional.of(hits.get(0));
        }
    }

    /** Versioned TSV ledger; duplicate IDs are dropped; a corrupt file throws and is left untouched. */
    public static void save(Path file, Collection<Tx> txs) throws java.io.IOException {
        List<String> lines = new ArrayList<>(List.of("v1"));
        for (Tx t : txs) lines.add(String.join("\t", t.id(), t.time().toString(), t.type().name(), t.amount().toPlainString(), clean(t.item()), clean(t.source())));
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(tmp, lines, StandardCharsets.UTF_8);
        if (Files.exists(file)) Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }
    private static String clean(String s) { return s.replaceAll("[\\t\\r\\n]", " "); }
    public static List<Tx> load(Path file) throws java.io.IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        if (lines.isEmpty() || !lines.get(0).equals("v1")) throw new java.io.IOException("unknown ledger format");
        Map<String, Tx> byId = new LinkedHashMap<>();
        for (String l : lines.subList(1, lines.size())) {
            String[] f = l.split("\t", -1);
            if (f.length != 6) throw new java.io.IOException("corrupt row");
            byId.putIfAbsent(f[0], new Tx(f[0], Instant.parse(f[1]), Type.valueOf(f[2]), new BigDecimal(f[3]), f[4], f[5]));
        }
        return new ArrayList<>(byId.values());
    }
}
