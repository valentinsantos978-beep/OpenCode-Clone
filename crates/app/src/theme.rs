//! Sistema de design Material 3 (Expressive) feito à mão para egui.
//! Cores, tipografia, formas, estados (hover/pressed), tonal elevation,
//! chips, botões, switch, FAB, campos, navegação e indicador ondulado.
use eframe::egui::{
    self, pos2, vec2, Align2, Color32, FontId, Rect, Response, Rounding, Sense, Shape, Stroke, Ui,
};

// ---- Paleta (tokens do M3, esquema escuro baseado em roxo) ----
pub const PRIMARY: Color32 = Color32::from_rgb(0xD0, 0xBC, 0xFF);
pub const ON_PRIMARY: Color32 = Color32::from_rgb(0x38, 0x1E, 0x72);
pub const PRIMARY_CONTAINER: Color32 = Color32::from_rgb(0x4F, 0x37, 0x8B);
pub const ON_PRIMARY_CONTAINER: Color32 = Color32::from_rgb(0xEA, 0xDD, 0xFF);
pub const SECONDARY_CONTAINER: Color32 = Color32::from_rgb(0x4A, 0x44, 0x58);
pub const ON_SECONDARY_CONTAINER: Color32 = Color32::from_rgb(0xE8, 0xDE, 0xF8);
pub const TERTIARY: Color32 = Color32::from_rgb(0xEF, 0xB8, 0xC8);
pub const SURFACE: Color32 = Color32::from_rgb(0x14, 0x12, 0x18);
pub const SURFACE_LOW: Color32 = Color32::from_rgb(0x1D, 0x1B, 0x20);
pub const SURFACE_CONTAINER: Color32 = Color32::from_rgb(0x21, 0x1F, 0x26);
pub const SURFACE_HIGH: Color32 = Color32::from_rgb(0x2B, 0x29, 0x30);
pub const SURFACE_HIGHEST: Color32 = Color32::from_rgb(0x36, 0x34, 0x3B);
pub const ON_SURFACE: Color32 = Color32::from_rgb(0xE6, 0xE0, 0xE9);
pub const ON_SURFACE_VARIANT: Color32 = Color32::from_rgb(0xCA, 0xC4, 0xD0);
pub const OUTLINE: Color32 = Color32::from_rgb(0x93, 0x8F, 0x99);
pub const INVERSE_SURFACE: Color32 = Color32::from_rgb(0xE6, 0xE0, 0xE9);
pub const INVERSE_ON: Color32 = Color32::from_rgb(0x32, 0x2F, 0x35);
pub const SUCCESS: Color32 = Color32::from_rgb(0xA8, 0xE6, 0xB8);

/// Tipografia e visuais globais.
pub fn apply(ctx: &egui::Context) {
    let mut style = (*ctx.style()).clone();
    style.spacing.item_spacing = vec2(12.0, 10.0);
    style.spacing.button_padding = vec2(20.0, 10.0);
    style.text_styles = [
        (egui::TextStyle::Heading, FontId::proportional(28.0)),
        (egui::TextStyle::Body, FontId::proportional(16.0)),
        (egui::TextStyle::Button, FontId::proportional(15.0)),
        (egui::TextStyle::Small, FontId::proportional(13.0)),
        (egui::TextStyle::Monospace, FontId::monospace(14.0)),
    ]
    .into();
    ctx.set_style(style);

    let mut v = egui::Visuals::dark();
    v.panel_fill = SURFACE;
    v.window_fill = SURFACE_CONTAINER;
    v.extreme_bg_color = SURFACE_HIGHEST;
    v.override_text_color = Some(ON_SURFACE);
    v.selection.bg_fill = PRIMARY_CONTAINER;
    v.selection.stroke = Stroke::new(1.0, ON_PRIMARY_CONTAINER);
    let r = Rounding::same(16.0);
    let w = &mut v.widgets;
    w.noninteractive.rounding = r;
    w.inactive.rounding = r;
    w.inactive.weak_bg_fill = SECONDARY_CONTAINER;
    w.inactive.bg_fill = SECONDARY_CONTAINER;
    w.inactive.fg_stroke = Stroke::new(1.0, ON_SURFACE);
    w.hovered.rounding = r;
    w.hovered.weak_bg_fill = PRIMARY_CONTAINER;
    w.hovered.bg_fill = PRIMARY_CONTAINER;
    w.hovered.fg_stroke = Stroke::new(1.0, ON_PRIMARY_CONTAINER);
    w.active.rounding = r;
    w.active.weak_bg_fill = PRIMARY;
    w.active.bg_fill = PRIMARY;
    w.active.fg_stroke = Stroke::new(1.0, ON_PRIMARY);
    ctx.set_visuals(v);
}

pub fn with_alpha(c: Color32, a: u8) -> Color32 {
    Color32::from_rgba_unmultiplied(c.r(), c.g(), c.b(), a)
}

pub fn lerp_color(a: Color32, b: Color32, t: f32) -> Color32 {
    let t = t.clamp(0.0, 1.0);
    let m = |x: u8, y: u8| (x as f32 + (y as f32 - x as f32) * t) as u8;
    Color32::from_rgb(m(a.r(), b.r()), m(a.g(), b.g()), m(a.b(), b.b()))
}

/// Camada de estado M3: 8% ao passar, 12% ao pressionar.
pub fn state_layer(ui: &Ui, rect: Rect, resp: &Response, color: Color32, rounding: Rounding) {
    let a = if resp.is_pointer_button_down_on() {
        31
    } else if resp.hovered() {
        20
    } else {
        0
    };
    if a > 0 {
        ui.painter().rect_filled(rect, rounding, with_alpha(color, a));
    }
}

#[derive(Clone, Copy, PartialEq)]
pub enum Btn {
    Filled,
    Tonal,
    Outlined,
    Text,
}

/// Forma em pílula genérica usada por botões, chips e FAB estendido.
#[allow(clippy::too_many_arguments)]
fn pill(
    ui: &mut Ui,
    text: &str,
    size: f32,
    height: f32,
    pad: f32,
    bg: Color32,
    fg: Color32,
    border: Option<Color32>,
) -> Response {
    let font = FontId::proportional(size);
    let tw = ui.painter().layout_no_wrap(text.to_owned(), font.clone(), fg).size().x;
    let (rect, resp) = ui.allocate_exact_size(vec2(tw + pad * 2.0, height), Sense::click());
    let r = Rounding::same(height / 2.0);
    let p = ui.painter();
    if bg != Color32::TRANSPARENT {
        p.rect_filled(rect, r, bg);
    }
    if let Some(b) = border {
        p.rect_stroke(rect, r, Stroke::new(1.0, b));
    }
    state_layer(ui, rect, &resp, fg, r);
    ui.painter().text(rect.center(), Align2::CENTER_CENTER, text, font, fg);
    resp
}

pub fn button(ui: &mut Ui, text: &str, kind: Btn) -> Response {
    let (bg, fg, border) = match kind {
        Btn::Filled => (PRIMARY, ON_PRIMARY, None),
        Btn::Tonal => (SECONDARY_CONTAINER, ON_SECONDARY_CONTAINER, None),
        Btn::Outlined => (Color32::TRANSPARENT, PRIMARY, Some(OUTLINE)),
        Btn::Text => (Color32::TRANSPARENT, PRIMARY, None),
    };
    pill(ui, text, 15.0, 44.0, 24.0, bg, fg, border)
}

/// Chip de filtro (selecionável).
pub fn chip(ui: &mut Ui, text: &str, selected: bool) -> Response {
    if selected {
        pill(ui, text, 14.0, 34.0, 16.0, SECONDARY_CONTAINER, ON_SECONDARY_CONTAINER, None)
    } else {
        pill(ui, text, 14.0, 34.0, 16.0, Color32::TRANSPARENT, ON_SURFACE_VARIANT, Some(OUTLINE))
    }
}

/// FAB estendido (ação principal).
pub fn fab(ui: &mut Ui, text: &str) -> Response {
    pill(ui, text, 16.0, 56.0, 24.0, PRIMARY_CONTAINER, ON_PRIMARY_CONTAINER, None)
}

/// Switch M3 com animação de thumb.
pub fn switch(ui: &mut Ui, value: &mut bool) -> Response {
    let (rect, resp) = ui.allocate_exact_size(vec2(52.0, 32.0), Sense::click());
    if resp.clicked() {
        *value = !*value;
    }
    let k = ui.ctx().animate_bool_with_time(resp.id.with("sw"), *value, 0.2);
    let p = ui.painter();
    p.rect_filled(rect, Rounding::same(16.0), lerp_color(SURFACE_HIGHEST, PRIMARY, k));
    if k < 0.5 {
        p.rect_stroke(rect.shrink(1.0), Rounding::same(15.0), Stroke::new(2.0, OUTLINE));
    }
    let radius = 8.0 + 4.0 * k;
    let cx = rect.left() + 16.0 + (rect.width() - 32.0) * k;
    p.circle_filled(
        pos2(cx, rect.center().y),
        radius,
        lerp_color(OUTLINE, ON_PRIMARY, k),
    );
    resp
}

/// Campo de texto preenchido (M3 "filled text field").
pub fn text_field(ui: &mut Ui, buf: &mut String, hint: &str, password: bool) -> Response {
    egui::Frame::none()
        .fill(SURFACE_HIGHEST)
        .rounding(Rounding::same(24.0))
        .inner_margin(egui::Margin::symmetric(18.0, 12.0))
        .show(ui, |ui| {
            ui.add(
                egui::TextEdit::singleline(buf)
                    .hint_text(hint)
                    .password(password)
                    .frame(false)
                    .desired_width(f32::INFINITY),
            )
        })
        .inner
}

/// Card de superfície com elevação tonal (0 = mais baixo, 3 = mais alto).
pub fn card(level: u8) -> egui::Frame {
    let fill = match level {
        0 => SURFACE_LOW,
        1 => SURFACE_CONTAINER,
        2 => SURFACE_HIGH,
        _ => SURFACE_HIGHEST,
    };
    egui::Frame::none()
        .fill(fill)
        .rounding(Rounding::same(28.0))
        .inner_margin(18.0)
}

/// Cabeçalho de tela (título grande + subtítulo).
pub fn header(ui: &mut Ui, title: &str, sub: &str) {
    ui.label(
        egui::RichText::new(title)
            .size(28.0)
            .strong()
            .color(PRIMARY),
    );
    ui.label(egui::RichText::new(sub).size(14.0).color(ON_SURFACE_VARIANT));
    ui.add_space(6.0);
}

/// Item de lista (usado em provedores).
pub fn list_item(ui: &mut Ui, title: &str, sub: &str, selected: bool) -> Response {
    let w = ui.available_width();
    let (rect, resp) = ui.allocate_exact_size(vec2(w, 62.0), Sense::click());
    let r = Rounding::same(18.0);
    let p = ui.painter().with_clip_rect(rect);
    if selected {
        p.rect_filled(rect, r, SECONDARY_CONTAINER);
    }
    state_layer(ui, rect, &resp, ON_SURFACE, r);
    let p = ui.painter().with_clip_rect(rect);
    p.text(
        rect.left_top() + vec2(18.0, 12.0),
        Align2::LEFT_TOP,
        title,
        FontId::proportional(16.0),
        if selected { ON_SECONDARY_CONTAINER } else { ON_SURFACE },
    );
    p.text(
        rect.left_top() + vec2(18.0, 34.0),
        Align2::LEFT_TOP,
        sub,
        FontId::proportional(13.0),
        ON_SURFACE_VARIANT,
    );
    resp
}

/// Snackbar (mensagem rápida).
pub fn snackbar(ui: &mut Ui, text: &str) {
    egui::Frame::none()
        .fill(INVERSE_SURFACE)
        .rounding(Rounding::same(14.0))
        .inner_margin(egui::Margin::symmetric(16.0, 10.0))
        .show(ui, |ui| {
            ui.label(egui::RichText::new(text).color(INVERSE_ON));
        });
}

/// Indicador de progresso ondulado (M3 Expressive "wavy").
pub fn wavy(ui: &mut Ui, width: f32, t: f64) {
    let (rect, _) = ui.allocate_exact_size(vec2(width, 18.0), Sense::hover());
    let n = 56;
    let mut pts = Vec::with_capacity(n + 1);
    for i in 0..=n {
        let f = i as f32 / n as f32;
        let x = rect.left() + f * rect.width();
        let y = rect.center().y
            + (f * std::f32::consts::TAU * 2.0 - t as f32 * 6.0).sin() * 6.0;
        pts.push(pos2(x, y));
    }
    ui.painter().add(Shape::line(pts, Stroke::new(3.0, PRIMARY)));
}

/// Curva com leve "estouro", dá o efeito expressivo ao indicador.
fn ease_out_back(t: f32) -> f32 {
    let t = t.clamp(0.0, 1.0);
    let c1 = 1.70158_f32;
    let c3 = c1 + 1.0;
    1.0 + c3 * (t - 1.0).powi(3) + c1 * (t - 1.0).powi(2)
}

/// Barra de navegação inferior com indicador em pílula animado.
/// `items` = (valor, ícone, rótulo).
pub fn nav_bar<T: PartialEq + Copy>(ui: &mut Ui, items: &[(T, &str, &str)], current: &mut T) {
    let w = ui.available_width() / items.len() as f32;
    ui.horizontal(|ui| {
        ui.spacing_mut().item_spacing.x = 0.0;
        for (value, icon, label) in items {
            let sel = *value == *current;
            let (rect, resp) = ui.allocate_exact_size(vec2(w, 68.0), Sense::click());
            let k = ui
                .ctx()
                .animate_bool_with_time(egui::Id::new(("nav", *label)), sel, 0.35);
            let e = ease_out_back(k);
            let cx = rect.center().x;
            let pill_w = 56.0 + 10.0 * e.clamp(0.0, 1.0);
            let pill_rect = Rect::from_center_size(pos2(cx, rect.top() + 20.0), vec2(pill_w, 32.0));
            let p = ui.painter();
            p.rect_filled(
                pill_rect,
                Rounding::same(16.0),
                lerp_color(SURFACE_LOW, SECONDARY_CONTAINER, e),
            );
            p.text(
                pill_rect.center(),
                Align2::CENTER_CENTER,
                *icon,
                FontId::proportional(20.0),
                lerp_color(ON_SURFACE_VARIANT, ON_SECONDARY_CONTAINER, e),
            );
            p.text(
                pos2(cx, rect.top() + 56.0),
                Align2::CENTER_CENTER,
                *label,
                FontId::proportional(12.0),
                lerp_color(ON_SURFACE_VARIANT, ON_SURFACE, e),
            );
            state_layer(ui, pill_rect, &resp, ON_SURFACE, Rounding::same(16.0));
            if resp.clicked() {
                *current = *value;
            }
        }
    });
}

/// Bolha de chat. Usuário e assistente têm cantos diferentes.
pub fn bubble_frame(is_user: bool) -> egui::Frame {
    let (fill, rounding) = if is_user {
        (PRIMARY_CONTAINER, Rounding { nw: 26.0, ne: 8.0, sw: 26.0, se: 26.0 })
    } else {
        (SURFACE_HIGH, Rounding { nw: 8.0, ne: 26.0, sw: 26.0, se: 26.0 })
    };
    egui::Frame::none()
        .fill(fill)
        .rounding(rounding)
        .inner_margin(egui::Margin::symmetric(16.0, 12.0))
}
