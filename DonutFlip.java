package flip;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.*;
import java.util.regex.*;

public class DonutFlip implements ClientModInitializer {
    record Price(double value, long time) {}
    static final Map<String, Price> WORTH = new HashMap<>(), ORDERS = new HashMap<>(), AH = new HashMap<>();

    // Si el mod no detecta precios, ajusta estas expresiones al texto real del servidor
    static final String NUM = "\\$\\s?([\\d,]+(?:\\.\\d+)?)\\s?([kKmMbB])?";
    static final Pattern WORTH_RX = Pattern.compile("(?i)(?:worth|value|price)\\D*?" + NUM);
    static final Pattern ORDER_RX = Pattern.compile("(?i)" + NUM + "\\s*each");
    static final Pattern AH_RX = Pattern.compile("(?i)price\\D*?" + NUM);

    @Override
    public void onInitializeClient() {
        KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.donutflip.open",
                InputConstants.KEY_K, KeyMapping.Category.register(Identifier.fromNamespaceAndPath("donutflip", "main"))));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) mc.gui.setScreen(new FlipScreen());
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> hs)) return;
            var server = mc.getCurrentServer();
            if (server == null || !server.ip.toLowerCase().contains("donutsmp")) return;
            int[] ticks = {0};
            ScreenEvents.afterTick(screen).register(s -> {
                if (++ticks[0] % 10 == 0) scan(hs);
            });
        });
    }

    static void scan(AbstractContainerScreen<?> screen) {
        String title = screen.getTitle().getString().toLowerCase();
        Map<String, Price> target;
        Pattern rx;
        if (title.contains("order")) { target = ORDERS; rx = ORDER_RX; }
        else if (title.contains("auction")) { target = AH; rx = AH_RX; }
        else if (title.contains("worth") || title.contains("price")) { target = WORTH; rx = WORTH_RX; }
        else return;

        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty() || stack.isEnchanted()) continue;
            ItemLore lore = stack.get(DataComponents.LORE);
            if (lore == null) continue;
            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            for (Component line : lore.lines()) {
                Matcher m = rx.matcher(line.getString());
                if (!m.find()) continue;
                double v = Double.parseDouble(m.group(1).replace(",", ""));
                String suf = m.group(2) == null ? "" : m.group(2).toLowerCase();
                v *= switch (suf) { case "k" -> 1e3; case "m" -> 1e6; case "b" -> 1e9; default -> 1; };
                if (target != ORDERS) v /= stack.getCount();
                Price old = target.get(id);
                // orders: la más alta; AH y worth: la más baja (últimos 5 min)
                boolean better = old == null || System.currentTimeMillis() - old.time() > 300_000
                        || (target == ORDERS ? v >= old.value() : v <= old.value());
                if (better) target.put(id, new Price(v, System.currentTimeMillis()));
                break;
            }
        }
    }
}
