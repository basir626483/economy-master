package economy_master;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class Client implements ClientModInitializer {
    private final Path dir = FabricLoader.getInstance().getConfigDir().resolve("economy_master");
    private Core.Parser parser;
    private List<Core.Tx> txs = new ArrayList<>();
    private Path ledger;
    private String server = "", status = "no rules";
    private boolean visible = true;

    @Override
    public void onInitializeClient() {
        loadRules();
        KeyMapping toggle = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.economy_master.hud", InputConstants.Type.KEYBOARD, InputConstants.KEY_H, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (toggle.consumeClick()) visible = !visible;
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay || parser == null || !selectServer()) return;
            parser.parse(message.getString(), Instant.now()).ifPresent(tx -> {
                txs.add(tx);
                try { Core.save(ledger, txs); status = "saved"; }
                catch (Exception e) { status = "SAVE FAILED"; }
            });
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("economy_master", "hud"), graphics -> {
            if (!visible || !selectServer()) return;
            Instant start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant();
            var s = Core.summarize(txs, start, Instant.MAX);
            var font = Minecraft.getInstance().font;
            String net = ledger == null ? "Unknown" : s.net().toPlainString();
            graphics.text(font, "Tracked net today: " + net, 4, 4, s.net().signum() < 0 ? 0xFFFF6B6B : 0xFF50C878);
            graphics.text(font, "Economy Master: " + status, 4, 15, 0xFFAAAAAA);
        });
    }

    /** One ledger per server address. A ledger that fails to load is never overwritten. */
    private boolean selectServer() {
        var data = Minecraft.getInstance().getCurrentServer();
        if (data == null) return false;
        if (!data.ip.equals(server)) {
            server = data.ip;
            ledger = null;
            txs = new ArrayList<>();
            Path file = dir.resolve(server.replaceAll("[^A-Za-z0-9.-]", "_") + ".tsv");
            try {
                if (Files.exists(file)) txs = Core.load(file);
                ledger = file;
                status = parser == null ? "no rules" : "waiting for messages";
            } catch (Exception e) { status = "ledger unreadable"; }
        }
        return ledger != null || status.equals("ledger unreadable");
    }

    /** rules.tsv lines: TYPE, a tab, then a whole-line regex with an (?<amount>...) group. */
    private void loadRules() {
        try {
            Files.createDirectories(dir);
            Path file = dir.resolve("rules.tsv");
            if (!Files.exists(file)) Files.writeString(file, "# Example (remove # and match your server):\n# SALE\tYou sold .+ for (?<amount>\\S+?)\\.\n");
            List<Core.Rule> rules = new ArrayList<>();
            for (String line : Files.readAllLines(file)) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] f = line.split("\t", 2);
                rules.add(new Core.Rule(Pattern.compile(f[1]), Core.Type.valueOf(f[0])));
            }
            if (!rules.isEmpty()) parser = new Core.Parser(rules);
        } catch (Exception e) { status = "bad rules.tsv"; }
    }
}
