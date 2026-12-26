//! Tema inspirado no Material 3 Expressive (paleta escura, cantos grandes,
//! botões em pílula, navegação com indicador animado). O egui não traz
//! componentes Material prontos, então estes são montados aqui.
use eframe::egui::{self, Align2, Color32, FontId, Response, Rounding, Sense, Stroke, Ui, Vec2, RichText};

pub const PRIMARY: Color32 = Color32::from_rgb(0xD0, 0xBC, 0xFF);
pub const ON_PRIMARY: Color32 = Color32::from_rgb(0x38, 0x1E, 0x72);
pub const PRIMARY_CONTAINER: Color32 = Color32::from_rgb(0x4F, 0x37, 0x8B);
pub const ON_PRIMARY_CONTAINER: Color32 = Color32::from_rgb(0xEA, 0xDD, 0xFF);
pub const SECONDARY_CONTAINER: Color32 = Color32::from_rgb(0x4A, 0x44, 0x58);
pub const TERTIARY: Color32 = Color32::from_rgb(0xEF, 0xB8, 0xC8);
pub const SURFACE: Color32 = Color32::from_rgb(0x14, 0x12, 0x18);
pub const SURFACE_CONTAINER: Color32 = Color32::from_rgb(0x21, 0x1F, 0x26);
pub const SURFACE_CONTAINER_HIGH: Color32 = Color32::from_rgb(0x2B, 0x29, 0x30);
pub const ON_SURFACE: Color32 = Color32::from_rgb(0xE6, 0xE0, 0xE9);
pub const ON_SURFACE_VARIANT: Color32 = Color32::from_rgb(0xCA, 0xC4, 0xD0);
pub const OUTLINE: Color32 = Color32::from_rgb(0x93, 0x8F, 0x99);

/// Aplica tipografia, formas e cores do tema.
pub fn apply(ctx: &egui::Context) {
    let mut style = (*ctx.style()).clone();
    style.spacing.item_spacing = Vec2::new(10.0, 10.0);
    style.spacing.button_padding = Vec2::new(16.0, 10.0);
    style.text_styles = [
        (egui::TextStyle::Heading, FontId::proportional(30.0)),
        (egui::TextStyle::Body, FontId::proportional(17.0)),
        (egui::TextStyle::Button, FontId::proportional(16.0)),
        (egui::TextStyle::Small, FontId::proportional(13.0)),
        (egui::TextStyle::Monospace, FontId::monospace(15.0)),
    ]
    .into();
    ctx.set_style(style);

    let mut v = egui::Visuals::dark();
    v.panel_fill = SURFACE;
    v.window_fill = SURFACE_CONTAINER;
    v.extreme_bg_color = SURFACE_CONTAINER_HIGH;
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

#[derive(Clone, Copy, PartialEq)]
pub enum Btn {
    Filled,
    Tonal,
    Outlined,
}

/// Botão em pílula no estilo M3.
pub fn button(ui: &mut Ui, text: &str, kind: Btn, min: Vec2) -> Response {
    let (fill, fg, stroke) = match kind {
        Btn::Filled => (PRIMARY, ON_PRIMARY, Stroke::NONE),
        Btn::Tonal => (SECONDARY_CONTAINER, ON_SURFACE, Stroke::NONE),
        Btn::Outlined => (Color32::TRANSPARENT, PRIMARY, Stroke::new(1.0, OUTLINE)),
    };
    let b = egui::Button::new(RichText::new(text).color(fg).strong())
        .fill(fill)
        .stroke(stroke)
        .rounding(Rounding::same(20.0))
        .min_size(min);
    ui.add(b)
}

/// Card com cantos grandes (M3 "large shape").
pub fn card(fill: Color32) -> egui::Frame {
    egui::Frame::none()
        .fill(fill)
        .rounding(Rounding::same(28.0))
        .inner_margin(16.0)
}

/// Título de seção.
pub fn title(ui: &mut Ui, text: &str) {
    ui.label(RichText::new(text).size(26.0).strong().color(PRIMARY));
}

/// Curva com leve "estouro", dá o efeito expressivo ao indicador.
fn ease_out_back(t: f32) -> f32 {
    let t = t.clamp(0.0, 1.0);
    let c1 = 1.70158_f32;
    let c3 = c1 + 1.0;
    1.0 + c3 * (t - 1.0).powi(3) + c1 * (t - 1.0).powi(2)
}

fn lerp_color(a: Color32, b: Color32, t: f32) -> Color32 {
    let t = t.clamp(0.0, 1.0);
    let m = |x: u8, y: u8| (x as f32 + (y as f32 - x as f32) * t) as u8;
    Color32::from_rgb(m(a.r(), b.r()), m(a.g(), b.g()), m(a.b(), b.b()))
}

/// Barra de navegação inferior com indicador em pílula animado.
/// `items` = (valor, ícone, rótulo).
pub fn nav_bar<T: PartialEq + Copy>(ui: &mut Ui, items: &[(T, &str, &str)], current: &mut T) {
    let w = ui.available_width() / items.len() as f32;
    ui.horizontal(|ui| {
        ui.spacing_mut().item_spacing.x = 0.0;
        for (value, icon, label) in items {
            let sel = *value == *current;
            let (rect, resp) = ui.allocate_exact_size(Vec2::new(w, 72.0), Sense::click());
            let k = ui
                .ctx()
                .animate_bool_with_time(egui::Id::new(("nav", *label)), sel, 0.35);
            let e = ease_out_back(k);
            let center_x = rect.center().x;
            let pill = egui::Rect::from_center_size(
                egui::pos2(center_x, rect.top() + 22.0),
                Vec2::new(64.0 * (0.8 + 0.2 * e), 32.0),
            );
            let fill = lerp_color(SURFACE, SECONDARY_CONTAINER, e);
            let icon_c = lerp_color(ON_SURFACE_VARIANT, ON_PRIMARY_CONTAINER, e);
            let p = ui.painter();
            p.rect_filled(pill, Rounding::same(16.0), fill);
            p.text(
                pill.center(),
                Align2::CENTER_CENTER,
                icon,
                FontId::proportional(20.0),
                icon_c,
            );
            p.text(
                egui::pos2(center_x, rect.top() + 56.0),
                Align2::CENTER_CENTER,
                label,
                FontId::proportional(13.0),
                lerp_color(ON_SURFACE_VARIANT, ON_SURFACE, e),
            );
            if resp.clicked() {
                *current = *value;
            }
        }
    });
}

/// Bolha de chat. Usuário e assistente têm cantos diferentes.
pub fn bubble_frame(is_user: bool) -> egui::Frame {
    let (fill, rounding) = if is_user {
        (
            PRIMARY_CONTAINER,
            Rounding { nw: 24.0, ne: 6.0, sw: 24.0, se: 24.0 },
        )
    } else {
        (
            SURFACE_CONTAINER_HIGH,
            Rounding { nw: 6.0, ne: 24.0, sw: 24.0, se: 24.0 },
        )
    };
    egui::Frame::none()
        .fill(fill)
        .rounding(rounding)
        .inner_margin(14.0)
}
