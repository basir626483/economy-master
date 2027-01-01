import economy_master.Core;
import economy_master.Core.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

public class CoreTest {
    static int n;
    static void check(boolean ok, String name) { n++; if (!ok) throw new AssertionError(name); }
    static BigDecimal d(String s) { return new BigDecimal(s); }
    static Tx tx(String id, Type t, String a) { return new Tx(id, Instant.EPOCH, t, d(a), "", "test"); }
    public static void main(String[] args) throws Exception {
        check(Core.money("$1,234.50").get().compareTo(d("1234.50")) == 0, "commas");
        check(Core.money("1.2k").get().compareTo(d("1200")) == 0, "suffix");
        check(Core.money("1.234,50").isEmpty() && Core.money("-5").isEmpty(), "reject");
        var txs = List.of(tx("a", Type.SALE, "100"), tx("b", Type.EXPENSE, "150"), tx("c", Type.REFUND_RECEIVED, "10"), tx("d", Type.TRANSFER, "999"), tx("e", Type.INVESTMENT, "500"));
        var s = Core.summarize(txs, Instant.EPOCH, Instant.MAX);
        check(s.net().compareTo(d("-40")) == 0 && s.capital().compareTo(d("500")) == 0, "summary");
        check(Core.summarize(List.of(), Instant.EPOCH, Instant.MAX).net().signum() == 0, "empty");
        check(Core.roiPercent(d("50"), d("200")).get().compareTo(d("25")) == 0, "roi");
        check(Core.roiPercent(d("1"), d("0")).isEmpty() && Core.paybackHours(d("1"), d("-1")).isEmpty(), "zero");
        // Fictional prices
        var r = Core.rank(List.of(new Item("diamond", d("100"), d("20"), d("0"), null), new Item("sugar_cane", d("5"), d("1000"), d("0"), null),
            new Item("emerald", d("35"), d("100"), d("0"), d("10")), new Item("unknown", null, d("9"), d("0"), null)), d("1"));
        check(r.size() == 3 && r.get(0).id().equals("sugar_cane") && r.get(2).id().equals("emerald"), "rank");
        var v = Core.value(Map.of("a", 64, "b", 1), Map.of("a", d("0.25")));
        check(v.total().compareTo(d("16")) == 0 && v.unpriced().equals(Set.of("b")), "value");
        var p = new Core.Parser(List.of(new Rule(Pattern.compile("Sold (?<item>.+) for (?<amount>\\S+)"), Type.SALE)));
        check(p.parse("Sold wheat for $2k", Instant.EPOCH).get().item().equals("wheat"), "parse");
        check(p.parse("Sold wheat for $2k", Instant.EPOCH.plusMillis(200)).isEmpty(), "dup");
        check(p.parse("<Bob> Sold wheat for $9", Instant.EPOCH).isEmpty(), "player chat spoof");
        Path f = Files.createTempDirectory("em").resolve("ledger.tsv");
        Core.save(f, List.of(txs.get(0), txs.get(0), txs.get(1)));
        check(Core.load(f).size() == 2, "persist");
        System.out.println(n + " checks passed");
    }
}
