package flip;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.*;

public class FlipScreen extends Screen {
    record Recipe(String out, int amount, Map<String, Integer> in) {}
    record Flip(String text, double profit, double margin) {}

    // Añade aquí más recetas: resultado, cantidad, ingredientes
    static final List<Recipe> RECIPES = List.of(
        new Recipe("hopper", 1, Map.of("iron_ingot", 5, "chest", 1)),
        new Recipe("piston", 1, Map.of("oak_planks", 3, "cobblestone", 4, "iron_ingot", 1, "redstone", 1)),
        new Recipe("golden_apple", 1, Map.of("apple", 1, "gold_ingot", 8)),
        new Recipe("golden_carrot", 1, Map.of("carrot", 1, "gold_nugget", 8)),
        new Recipe("tnt", 1, Map.of("gunpowder", 5, "sand", 4)),
        new Recipe("end_crystal", 1, Map.of("glass", 7, "ender_eye", 1, "ghast_tear", 1)),
        new Recipe("respawn_anchor", 1, Map.of("crying_obsidian", 6, "glowstone", 3)),
        new Recipe("firework_rocket", 3, Map.of("paper", 1, "gunpowder", 1)),
        new Recipe("bone_meal", 3, Map.of("bone", 1)),
        new Recipe("iron_block", 1, Map.of("iron_ingot", 9)));

    public FlipScreen() { super(Component.literal("Donut Flip")); }

    static Double fresh(Map<String, DonutFlip.Price> map, String id) {
        var p = map.get(id);
        return p == null || System.currentTimeMillis() - p.time() > 1_800_000 ? null : p.value();
    }

    static void add(List<Flip> list, String name, double cost, String id) {
        double best = 0;
        String where = "";
        Double w = fresh(DonutFlip.WORTH, id), a = fresh(DonutFlip.AH, id), o = fresh(DonutFlip.ORDERS, id);
        if (w != null) { best = w; where = "/sell"; }
        if (o != null && o > best) { best = o; where = "/orders"; }
        if (a != null && a > best) { best = a; where = "/ah (sin garantía)"; }
        double profit = best - cost;
        if (profit <= 0 || cost <= 0) return;
        list.add(new Flip(String.format("%s: coste $%,.0f -> $%,.0f en %s | +$%,.0f (%.0f%%)",
                name, cost, best, where, profit, profit / cost * 100), profit, profit / cost));
    }

    static List<Flip> analyze() {
        List<Flip> list = new ArrayList<>();
        // Comprar con una order y revender
        for (String id : DonutFlip.ORDERS.keySet()) {
            Double cost = fresh(DonutFlip.ORDERS, id);
            if (cost != null) add(list, id, cost, id);
        }
        // Comprar materiales con orders, fabricar y vender
        for (Recipe r : RECIPES) {
            double cost = 0;
            boolean complete = true;
            for (var e : r.in().entrySet()) {
                Double p = fresh(DonutFlip.ORDERS, e.getKey());
                if (p == null) { complete = false; break; }
                cost += p * e.getValue();
            }
            if (complete) add(list, "Fabricar " + r.out(), cost / r.amount(), r.out());
        }
        list.sort(Comparator.comparingDouble(Flip::margin).reversed());
        return list;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        super.extractRenderState(ctx, mouseX, mouseY, delta);
        ctx.centeredText(font, "Donut Flip (por margen, precio por unidad)", width / 2, 12, 0xFFFFD700);
        ctx.text(font, "Leídos -> worth: " + DonutFlip.WORTH.size()
                + "  orders: " + DonutFlip.ORDERS.size() + "  ah: " + DonutFlip.AH.size(), 12, 28, 0xFFAAAAAA);
        int y = 46;
        for (Flip f : analyze()) {
            if (y > height - 15) break;
            ctx.text(font, f.text(), 12, y, 0xFF55FF55);
            y += 12;
        }
        if (y == 46) ctx.text(font, "Sin datos: abre /worth, /orders y /ah y pasa páginas.", 12, y, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
