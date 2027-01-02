package com.miejercito.client;

import com.miejercito.RealmNet;
import com.miejercito.Voyages;
import com.miejercito.mundo.via.Link;
import com.miejercito.mundo.via.Planner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** La ventana de viajes de una estacion: a la izquierda los destinos; a la derecha la ruta, el precio desglosado y el pago. */
public class TravelScreen extends Screen {
    private static final int ROW = 21, INK = 0xffe9dcc0, DIM = 0xffa89878, GOLD = 0xfff0c050, BAD = 0xfff07858;
    private static final String[] MODES = {"carruaje", "barco", "nave celeste"}, TITLES = {"Parada de ", "Puerto de ", "Embarcadero celeste de "};

    private final Voyages.Offer offer;
    private final List<Voyages.Place> shown = new ArrayList<>();
    private EditBox search;
    private String typed = "";
    private double scroll;
    @Nullable private Voyages.Place chosen;
    @Nullable private Voyages.Quote quote;
    private boolean waiting;
    private int service = 1, wish;
    private int x0, y0, wide, high, split;
    private Button pay;

    private TravelScreen(Voyages.Offer offer) {
        super(Component.literal(TITLES[Mth.clamp(offer.mode(), 0, 2)] + offer.town()));
        this.offer = offer;
    }

    public static void open(Voyages.Offer offer) { Minecraft.getInstance().setScreen(new TravelScreen(offer)); }

    public static void quote(Voyages.Quote q) {
        if (!(Minecraft.getInstance().screen instanceof TravelScreen s)) return;
        s.quote = q;
        s.waiting = false;
        s.refresh();
    }

    /** Elige un destino como si se hubiera pulsado; para las pruebas. */
    public static boolean pick(String name) {
        if (!(Minecraft.getInstance().screen instanceof TravelScreen s)) return false;
        for (Voyages.Place p : s.offer.places()) if (p.name().equals(name)) {
            s.choose(p);
            return true;
        }
        return false;
    }

    @Nullable
    public static Voyages.Quote current() { return Minecraft.getInstance().screen instanceof TravelScreen s && !s.waiting ? s.quote : null; }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        wide = Math.min(width - 12, 430);
        high = Math.min(height - 12, 246);
        x0 = (width - wide) / 2;
        y0 = (height - high) / 2;
        split = x0 + (int) (wide * 0.43);
        search = new EditBox(font, x0 + 9, y0 + 25, split - x0 - 17, 14, Component.literal("Buscar"));
        search.setHint(Component.literal("Buscar destino…"));
        search.setValue(typed);
        search.setResponder(s -> {
            typed = s;
            scroll = 0;
            filter();
        });
        addRenderableWidget(search);
        int right = x0 + wide - 9, w = (right - split - 8) / 4;
        for (int i = 0; i < 4; i++) {
            int n = i;
            Button b = Button.builder(Component.literal(Planner.Service.values()[i].label), q -> {
                service = n;
                ask();
                refresh();
            }).bounds(split + 8 + i * w, y0 + 38, w - 2, 14).build();
            b.active = service != i;
            addRenderableWidget(b);
        }
        w = (right - split - 8) / 3;
        for (int i = 0; i < 3; i++) {
            int n = i;
            Button b = Button.builder(Component.literal(Planner.Wish.values()[i].label), q -> {
                wish = n;
                ask();
                refresh();
            }).bounds(split + 8 + i * w, y0 + 54, w - 2, 14).build();
            b.active = wish != i;
            addRenderableWidget(b);
        }
        pay = addRenderableWidget(Button.builder(Component.literal("Pagar y viajar"), b -> {
            if (quote == null || quote.total() <= 0) return;
            b.active = false;
            RealmNet.toServer(new Voyages.Buy(quote.id()));
            onClose();
        }).bounds(split + 8, y0 + high - 24, right - split - 8, 17).build());
        if (!offer.ticket().isEmpty()) addRenderableWidget(Button.builder(Component.literal("Cancelar viaje"), b -> {
            RealmNet.toServer(new Voyages.Cancel());
            onClose();
        }).bounds(x0 + 9, y0 + high - 24, split - x0 - 17, 17).build());
        filter();
        refresh();
    }

    private void refresh() {
        if (pay == null) return;
        boolean ok = quote != null && !waiting && quote.total() > 0 && offer.ticket().isEmpty();
        pay.active = ok && quote.enough();
        pay.setMessage(Component.literal(!ok ? "Elige un destino" : quote.enough() ? "Pagar " + quote.total() + " esmeraldas y viajar" : "No te alcanza (" + quote.total() + " esmeraldas)"));
        int n = 0;
        for (var c : children()) if (c instanceof Button b && b != pay) {
            if (n < 4) b.active = service != n;
            else if (n < 7) b.active = wish != n - 4;
            n++;
        }
    }

    private void filter() {
        shown.clear();
        String t = typed.toLowerCase(Locale.ROOT).trim();
        for (Voyages.Place p : offer.places()) if (t.isEmpty() || (p.name() + " " + p.kind() + " " + p.realm()).toLowerCase(Locale.ROOT).contains(t)) shown.add(p);
    }

    private void choose(Voyages.Place p) {
        chosen = p;
        quote = null;
        if (p.closed().isEmpty()) ask();
        refresh();
    }

    private void ask() {
        if (chosen == null || !chosen.closed().isEmpty()) return;
        waiting = true;
        RealmNet.toServer(new Voyages.Ask(chosen.key(), service, wish));
    }

    private int top() { return y0 + 43; }

    private int bottom() { return y0 + high - (offer.ticket().isEmpty() ? 9 : 29); }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (mx >= x0 + 8 && mx < split - 6 && my >= top() && my < bottom()) {
            int n = (int) ((my - top() + scroll) / ROW);
            if (n >= 0 && n < shown.size()) {
                choose(shown.get(n));
                Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1));
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double by) {
        scroll = Mth.clamp(scroll - by * ROW * 1.5, 0, Math.max(0, shown.size() * ROW - (bottom() - top())));
        return true;
    }

    private static String time(int s) { return s < 60 ? s + " s" : s < 3600 ? s / 60 + " min" : s / 3600 + " h " + s / 60 % 60 + " min"; }

    private String cut(String s, int most) { return font.width(s) <= most ? s : font.plainSubstrByWidth(s, most - 6) + "…"; }

    private int lines(GuiGraphics g, String text, int x, int y, int w, int color) {
        for (FormattedCharSequence row : font.split(Component.literal(text), w)) {
            g.drawString(font, row, x, y, color, false);
            y += 10;
        }
        return y;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        g.fill(x0 - 2, y0 - 2, x0 + wide + 2, y0 + high + 2, 0xff0c0805);
        g.fillGradient(x0, y0, x0 + wide, y0 + high, 0xff3a2a1c, 0xff2a1d13);
        g.renderOutline(x0, y0, wide, high, 0xff8a6a3a);
        g.fill(x0 + 1, y0 + 1, x0 + wide - 1, y0 + 19, 0xff4e3822);
        g.drawString(font, title, x0 + 9, y0 + 6, GOLD, true);
        g.fill(split, y0 + 20, split + 1, y0 + high - 1, 0xff6a5030);
        list(g, mx, my);
        detail(g);
        super.render(g, mx, my, partial);
    }

    private void list(GuiGraphics g, int mx, int my) {
        int left = x0 + 8, right = split - 6;
        g.fill(left, top(), right, bottom(), 0x60000000);
        g.enableScissor(left, top(), right, bottom());
        for (int i = (int) (scroll / ROW); i < shown.size(); i++) {
            int y = top() + i * ROW - (int) scroll;
            if (y > bottom()) break;
            Voyages.Place p = shown.get(i);
            boolean shut = !p.closed().isEmpty(), over = mx >= left && mx < right && my >= y && my < y + ROW && my >= top() && my < bottom();
            if (p == chosen) g.fill(left, y, right, y + ROW - 1, 0xff6a4c26);
            else if (over) g.fill(left, y, right, y + ROW - 1, 0x50ffffff);
            g.fill(left, y, left + 2, y + ROW - 1, 0xff000000 | p.color());
            String price = shut ? "—" : "≈" + p.price() + " ◆";
            g.drawString(font, cut(p.name(), right - left - 14 - font.width(price)), left + 6, y + 2, shut ? DIM : INK, false);
            g.drawString(font, price, right - 4 - font.width(price), y + 2, shut ? DIM : GOLD, false);
            g.drawString(font, cut(shut ? p.closed() : p.distance() + " m · " + time(p.seconds()) + " · " + p.kind(), right - left - 10), left + 6, y + 11, shut ? BAD : DIM, false);
        }
        g.disableScissor();
        if (shown.isEmpty()) lines(g, offer.places().isEmpty() ? offer.more() ? "Aún se están explorando las rutas de mar. Vuelve en un momento." : "Hoy no sale nada desde aquí." : "Ningún destino con ese nombre.", left + 5, top() + 6, right - left - 10, DIM);
        int all = shown.size() * ROW, view = bottom() - top();
        if (all > view) {
            int h = Math.max(12, view * view / all), y = top() + (int) (scroll * (view - h) / (all - view));
            g.fill(right - 2, y, right, y + h, 0xffa08050);
        }
    }

    private void detail(GuiGraphics g) {
        int x = split + 9, w = x0 + wide - 9 - x, y = y0 + 25;
        if (chosen == null) {
            g.drawString(font, "¿Adónde vamos?", x, y, INK, false);
            y = y0 + 76;
            lines(g, offer.ticket().isEmpty() ? "Elige un destino de la lista. Antes de pagar verás la ruta, lo que se tarda y el precio desglosado." : "Ya tienes pagado un viaje a " + offer.ticket() + ". Si lo cancelas se te devuelven " + offer.refund() + " esmeraldas.", x, y, w, DIM);
            return;
        }
        g.drawString(font, cut(chosen.name() + " · " + chosen.realm(), w), x, y, INK, false);
        y = y0 + 73;
        if (!chosen.closed().isEmpty()) {
            lines(g, "Hoy no se puede ir: " + chosen.closed() + ".", x, y, w, BAD);
            return;
        }
        if (waiting || quote == null) {
            g.drawString(font, "Calculando la ruta" + ".".repeat((int) (net.minecraft.Util.getMillis() / 400 % 4)), x, y, DIM, false);
            return;
        }
        if (!quote.problem().isEmpty()) {
            lines(g, quote.problem() + " No se cobra nada.", x, y, w, BAD);
            return;
        }
        int floor = y0 + high - 28 - (quote.toll() > 0 ? 40 : 30);
        for (Voyages.Leg l : quote.legs()) {
            if (y > floor - 20) {
                g.drawString(font, "…", x, y, DIM, false);
                break;
            }
            String fare = l.fare() + " ◆";
            g.drawString(font, cut((quote.legs().indexOf(l) + 1) + ". " + l.from() + " → " + l.to(), w - font.width(fare) - 6), x, y, INK, false);
            g.drawString(font, fare, x + w - font.width(fare), y, GOLD, false);
            g.drawString(font, cut(l.vehicle() + " · " + l.length() + " m · " + time(l.seconds()) + (l.state().isEmpty() ? "" : " · firme " + l.state()), w), x + 8, y + 10, DIM, false);
            g.drawString(font, cut(l.via(), w - 8), x + 8, y + 20, 0xff8a7a5c, false);
            y += 33;
        }
        y = floor;
        g.fill(x, y - 3, x + w, y - 2, 0xff6a5030);
        g.drawString(font, "Tiempo: " + time(quote.seconds()), x, y, INK, false);
        String risk = "Riesgo " + quote.risk() + "/10";
        g.drawString(font, risk, x + w - font.width(risk), y, quote.risk() >= 6 ? BAD : quote.risk() >= 3 ? GOLD : 0xff90d080, false);
        y += 10;
        String sum = "Billete " + quote.fare() + " ◆" + (quote.toll() > 0 ? " + peajes " + quote.toll() + " ◆" : ", sin peajes");
        g.drawString(font, sum, x, y, INK, false);
        y += 10;
        if (quote.toll() > 0) {
            g.drawString(font, cut("Fronteras: " + quote.borders(), w), x, y, DIM, false);
            y += 10;
        }
        g.drawString(font, "Total: " + quote.total() + " esmeraldas", x, y, GOLD, false);
    }
}
