//! OpenCode Clone — interface Material 3 (Expressive) em egui, para Android e desktop.
mod games;
mod theme;

use eframe::egui::{self, vec2, Color32, Margin, RichText};
use opencode_core::{
    chat::{self, Msg},
    providers::{self, Kind},
};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::sync::mpsc::{self, Receiver, TryRecvError};
use std::time::Duration;
use theme::Btn;

#[derive(PartialEq, Clone, Copy)]
enum Tab {
    Chat,
    Providers,
    Games,
    About,
}

#[derive(PartialEq, Clone, Copy)]
enum GameKind {
    Snake,
    Game2048,
    TicTac,
    Reaction,
    Memory,
}

/// Tudo que é salvo no dispositivo entre execuções.
#[derive(Serialize, Deserialize, Default)]
struct Saved {
    keys: HashMap<String, String>,
    provider_id: String,
    custom_base: String,
    custom_model: String,
}

pub struct OpenCodeApp {
    tab: Tab,
    provider_idx: usize,
    search: String,
    cat: usize,
    keys: HashMap<String, String>,
    key_input: String,
    custom_base: String,
    custom_model: String,
    messages: Vec<Msg>,
    input: String,
    pending: Option<Receiver<Result<String, String>>>,
    toast: Option<(String, f64)>,
    now: f64,
    game: GameKind,
    snake: games::Snake,
    game2048: games::Game2048,
    tictac: games::TicTac,
    reaction: games::Reaction,
    memory: games::Memory,
}

impl OpenCodeApp {
    pub fn new(cc: &eframe::CreationContext<'_>) -> Self {
        let saved: Saved = cc
            .storage
            .and_then(|s| s.get_string("state"))
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_default();

        theme::apply(&cc.egui_ctx);

        let provider_idx = providers::ALL
            .iter()
            .position(|p| p.id == saved.provider_id)
            .unwrap_or(0);

        Self {
            tab: Tab::Chat,
            provider_idx,
            search: String::new(),
            cat: 0,
            keys: saved.keys,
            key_input: String::new(),
            custom_base: if saved.custom_base.is_empty() {
                "http://192.168.0.10:11434/v1".into()
            } else {
                saved.custom_base
            },
            custom_model: if saved.custom_model.is_empty() { "llama3.2".into() } else { saved.custom_model },
            messages: vec![Msg {
                role: "assistant".into(),
                content: "Olá! Eu sou o OpenCode Clone. Escolha um provedor, cole a API key e me peça algo. Enquanto isso, divirta-se nos mini-jogos 🎮".into(),
            }],
            input: String::new(),
            pending: None,
            toast: None,
            now: 0.0,
            game: GameKind::Snake,
            snake: games::Snake::new(),
            game2048: games::Game2048::new(),
            tictac: games::TicTac::new(),
            reaction: games::Reaction::new(),
            memory: games::Memory::new(0x1234_5678_9ABC_DEF1),
        }
    }

    fn current(&self) -> providers::Provider {
        providers::ALL[self.provider_idx]
    }

    /// (tipo, base_url, modelo) efetivos para o provedor atual.
    fn endpoint(&self) -> (Kind, String, String) {
        let p = self.current();
        if p.id == "custom" {
            (Kind::OpenAi, self.custom_base.trim().to_string(), self.custom_model.trim().to_string())
        } else {
            (p.kind, p.base_url.to_string(), p.default_model.to_string())
        }
    }

    fn key_for_current(&self) -> String {
        self.keys.get(self.current().id).cloned().unwrap_or_default()
    }

    fn show_toast(&mut self, text: impl Into<String>) {
        self.toast = Some((text.into(), self.now));
    }

    fn send(&mut self) {
        let text = self.input.trim().to_string();
        if text.is_empty() || self.pending.is_some() {
            return;
        }
        self.input.clear();
        self.messages.push(Msg { role: "user".into(), content: text });

        let p = self.current();
        if p.key_required && self.key_for_current().is_empty() {
            self.show_toast(format!("Falta a API key de {}", p.name));
        }
        let (kind, base, model) = self.endpoint();
        let key = self.key_for_current();
        let msgs = self.messages.clone();
        let (tx, rx) = mpsc::channel();
        std::thread::spawn(move || {
            let _ = tx.send(chat::complete(kind, &base, &model, &key, &msgs));
        });
        self.pending = Some(rx);
    }

    fn poll_chat(&mut self) {
        let result = match self.pending.as_ref().map(|rx| rx.try_recv()) {
            Some(Ok(r)) => Some(r),
            Some(Err(TryRecvError::Disconnected)) => Some(Err("conexão interrompida".to_string())),
            _ => None,
        };
        if let Some(r) = result {
            self.pending = None;
            match r {
                Ok(text) => self.messages.push(Msg { role: "assistant".into(), content: text }),
                Err(e) => self.messages.push(Msg { role: "assistant".into(), content: format!("⚠ Erro: {e}") }),
            }
        }
    }

    fn save_state(&self) -> String {
        let saved = Saved {
            keys: self.keys.clone(),
            provider_id: self.current().id.to_string(),
            custom_base: self.custom_base.clone(),
            custom_model: self.custom_model.clone(),
        };
        serde_json::to_string(&saved).unwrap_or_default()
    }
}

impl eframe::App for OpenCodeApp {
    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        let now = ctx.input(|i| i.time);
        // Delta do frame, travado em 100 ms para o jogo não "pular".
        let dt = (now - self.now).clamp(0.0, 0.1);
        self.now = now;
        self.poll_chat();

        // Área segura: espaço ocupado pela barra de status e pelos gestos.
        let (top_in, bot_in) = safe_insets(ctx);

        // Otimização de bateria: 60 fps só quando algo se move (jogo ou chat
        // aguardando resposta); no resto, acorda a cada 500 ms.
        if self.pending.is_some() || self.tab == Tab::Games {
            ctx.request_repaint();
        } else {
            ctx.request_repaint_after(Duration::from_millis(500));
        }

        egui::TopBottomPanel::top("top")
            .frame(
                egui::Frame::none()
                    .fill(theme::SURFACE)
                    .inner_margin(Margin { left: 18.0, right: 18.0, top: 12.0 + top_in, bottom: 10.0 }),
            )
            .show(ctx, |ui| {
                ui.label(RichText::new("OpenCode").size(30.0).strong().color(theme::PRIMARY));
                ui.label(
                    RichText::new(format!("● {}", self.current().name))
                        .size(13.0)
                        .color(theme::ON_SURFACE_VARIANT),
                );
            });

        egui::TopBottomPanel::bottom("nav")
            .frame(
                egui::Frame::none()
                    .fill(theme::SURFACE_LOW)
                    .inner_margin(Margin { left: 8.0, right: 8.0, top: 8.0, bottom: 8.0 + bot_in }),
            )
            .show(ctx, |ui| {
                let items = [
                    (Tab::Chat, "💬", "Chat"),
                    (Tab::Providers, "🔌", "Provedores"),
                    (Tab::Games, "🎮", "Jogos"),
                    (Tab::About, "ℹ", "Sobre"),
                ];
                theme::nav_bar(ui, &items, &mut self.tab);
            });

        egui::CentralPanel::default()
            .frame(
                egui::Frame::none()
                    .fill(theme::SURFACE)
                    .inner_margin(Margin { left: 14.0, right: 14.0, top: 8.0, bottom: 0.0 }),
            )
            .show(ctx, |ui| {
                if let Some((text, t0)) = self.toast.clone() {
                    if now - t0 < 3.0 {
                        theme::snackbar(ui, &text);
                        ui.add_space(6.0);
                    }
                }
                match self.tab {
                    Tab::Chat => self.chat_tab(ui),
                    Tab::Providers => self.providers_tab(ui),
                    Tab::Games => self.games_tab(ui, dt),
                    Tab::About => self.about_tab(ui),
                }
            });
    }

    fn save(&mut self, storage: &mut dyn eframe::Storage) {
        storage.set_string("state", self.save_state());
    }
}

impl OpenCodeApp {
    fn chat_tab(&mut self, ui: &mut egui::Ui) {
        let p = self.current();
        let (_, _, model) = self.endpoint();
        theme::header(ui, "Conversa", &format!("{} · {}", p.name, model));

        let h = (ui.available_height() - 76.0).max(120.0);
        egui::ScrollArea::vertical()
            .stick_to_bottom(true)
            .max_height(h)
            .show(ui, |ui| {
                for m in &self.messages {
                    let is_user = m.role == "user";
                    let align = if is_user { egui::Align::RIGHT } else { egui::Align::LEFT };
                    ui.with_layout(egui::Layout::top_down(align), |ui| {
                        theme::bubble_frame(is_user).show(ui, |ui| {
                            ui.set_max_width(ui.available_width() * 0.85);
                            ui.label(m.content.as_str());
                        });
                    });
                }
                if self.pending.is_some() {
                    theme::wavy(ui, 140.0, self.now);
                    ui.label(RichText::new("Pensando...").color(theme::ON_SURFACE_VARIANT));
                }
            });

        ui.add_space(6.0);
        ui.horizontal(|ui| {
            let w = (ui.available_width() - 120.0).max(100.0);
            let resp = ui
                .allocate_ui(vec2(w, 56.0), |ui| {
                    theme::text_field(ui, &mut self.input, "Digite sua mensagem", false)
                })
                .inner;
            let enter = resp.lost_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter));
            let clicked = theme::fab(ui, "Enviar").clicked();
            if clicked || enter {
                self.send();
            }
        });
    }

    fn providers_tab(&mut self, ui: &mut egui::Ui) {
        theme::header(
            ui,
            "Provedores",
            &format!("{} provedores disponíveis", providers::ALL.len()),
        );
        theme::text_field(ui, &mut self.search, "Buscar provedor...", false);

        // categorias únicas, na ordem do catálogo
        let mut cats: Vec<&'static str> = vec!["Todos"];
        for p in providers::ALL {
            if !cats.contains(&p.category) {
                cats.push(p.category);
            }
        }
        ui.add_space(4.0);
        egui::ScrollArea::horizontal().id_source("cats").show(ui, |ui| {
            ui.horizontal(|ui| {
                for (i, c) in cats.iter().enumerate() {
                    if theme::chip(ui, c, self.cat == i).clicked() {
                        self.cat = i;
                    }
                }
            });
        });

        let q = self.search.to_lowercase();
        let cat_name = cats[self.cat.min(cats.len() - 1)];
        let list: Vec<usize> = (0..providers::ALL.len())
            .filter(|&i| {
                let p = &providers::ALL[i];
                (self.cat == 0 || p.category == cat_name)
                    && (q.is_empty() || p.name.to_lowercase().contains(&q) || p.category.to_lowercase().contains(&q))
            })
            .collect();
        ui.label(RichText::new(format!("{} resultados", list.len())).color(theme::ON_SURFACE_VARIANT));

        let mut chosen = None;
        let list_h = (ui.available_height() * 0.42).max(160.0);
        egui::ScrollArea::vertical()
            .id_source("plist")
            .max_height(list_h)
            .show(ui, |ui| {
                for &i in &list {
                    let p = providers::ALL[i];
                    if theme::list_item(ui, p.name, p.category, i == self.provider_idx).clicked() {
                        chosen = Some(i);
                    }
                }
            });
        if let Some(i) = chosen {
            self.provider_idx = i;
            self.key_input.clear();
        }

        ui.add_space(6.0);
        let p = self.current();
        egui::ScrollArea::vertical().id_source("detail").show(ui, |ui| {
            theme::card(2).show(ui, |ui| {
                ui.label(RichText::new(p.name).size(22.0).strong());
                ui.label(
                    RichText::new(format!(
                        "Tipo: {:?} · {}",
                        p.kind,
                        if p.base_url.is_empty() { "-" } else { p.base_url }
                    ))
                    .small()
                    .color(theme::ON_SURFACE_VARIANT),
                );
                if p.id == "custom" {
                    theme::text_field(ui, &mut self.custom_base, "URL base (ex: http://192.168.0.10:11434/v1)", false);
                    ui.add_space(6.0);
                    theme::text_field(ui, &mut self.custom_model, "Nome do modelo", false);
                }
                let has_key = !self.key_for_current().is_empty();
                let status = if has_key {
                    RichText::new("✔ chave salva").color(theme::SUCCESS)
                } else if p.key_required {
                    RichText::new("✖ API key obrigatória").color(theme::TERTIARY)
                } else {
                    RichText::new("API key opcional").color(theme::ON_SURFACE_VARIANT)
                };
                ui.label(status);
                theme::text_field(ui, &mut self.key_input, "Cole a API key aqui", true);
                ui.add_space(6.0);
                ui.horizontal_wrapped(|ui| {
                    if theme::button(ui, "Salvar", Btn::Filled).clicked() {
                        let key = self.key_input.trim().to_string();
                        if !key.is_empty() {
                            self.keys.insert(p.id.to_string(), key);
                            self.key_input.clear();
                            self.show_toast(format!("Chave de {} salva", p.name));
                        }
                    }
                    if theme::button(ui, "Remover", Btn::Outlined).clicked() {
                        self.keys.remove(p.id);
                        self.show_toast("Chave removida");
                    }
                    if theme::button(ui, "Usar no chat", Btn::Tonal).clicked() {
                        self.tab = Tab::Chat;
                    }
                });
            });
        });
    }

    fn games_tab(&mut self, ui: &mut egui::Ui, dt: f64) {
        theme::header(ui, "Mini-jogos", "Divirta-se enquanto o agente trabalha 😄");
        egui::ScrollArea::horizontal().id_source("games_chips").show(ui, |ui| {
            ui.horizontal(|ui| {
                let list = [
                    (GameKind::Snake, "🐍 Snake"),
                    (GameKind::Game2048, "🔢 2048"),
                    (GameKind::TicTac, "❌ Velha"),
                    (GameKind::Reaction, "⚡ Reação"),
                    (GameKind::Memory, "🧠 Memória"),
                ];
                for (g, label) in list {
                    if theme::chip(ui, label, self.game == g).clicked() {
                        self.game = g;
                    }
                }
            });
        });
        ui.add_space(6.0);
        egui::ScrollArea::vertical().id_source("game_area").show(ui, |ui| {
            theme::card(1).show(ui, |ui| match self.game {
                GameKind::Snake => self.snake.ui(ui, dt),
                GameKind::Game2048 => self.game2048.ui(ui),
                GameKind::TicTac => self.tictac.ui(ui),
                GameKind::Reaction => self.reaction.ui(ui, self.now),
                GameKind::Memory => self.memory.ui(ui, self.now),
            });
        });
    }

    fn about_tab(&mut self, ui: &mut egui::Ui) {
        theme::header(ui, "Sobre", "OpenCode Clone para Android");
        theme::card(1).show(ui, |ui| {
            ui.label(
                RichText::new(format!(
                    "Versão {} · {} provedores de IA",
                    env!("CARGO_PKG_VERSION"),
                    providers::ALL.len()
                ))
                .size(18.0)
                .strong(),
            );
            ui.add_space(6.0);
            ui.label("• Chat com provedores que usam API key (formato OpenAI ou Anthropic).");
            ui.label("• Modo demo offline para testar sem chave.");
            ui.label("• Provedores locais (Ollama, LM Studio, etc.): use o IP do PC na rede Wi-Fi, não localhost.");
            ui.label("• As chaves ficam salvas só neste aparelho.");
            ui.label("• Mini-jogos: Snake, 2048, Jogo da Velha, Reação e Memória.");
        });
        ui.add_space(8.0);
        theme::card(3).show(ui, |ui| {
            ui.label(RichText::new("Build automático").strong().color(theme::PRIMARY));
            ui.label("O APK é gerado pelo GitHub Actions a cada push. Baixe em Actions → Artifacts.");
        });
    }
}

// ---------------------------------------------------------------- área segura

#[cfg(target_os = "android")]
thread_local! {
    // eframe roda na mesma thread do android_main, então guardamos aqui o
    // AndroidApp para consultar a área visível (content_rect) a cada frame.
    static ANDROID: std::cell::RefCell<Option<android_activity::AndroidApp>> =
        std::cell::RefCell::new(None);
}

/// (topo, base) em pontos ocupados por barra de status e gestos.
fn safe_insets(ctx: &egui::Context) -> (f32, f32) {
    #[cfg(target_os = "android")]
    {
        let ppp = ctx.pixels_per_point();
        let h = ctx.screen_rect().height();
        let rect = ANDROID.with(|a| a.borrow().as_ref().map(|app| app.content_rect()));
        if let Some(r) = rect {
            if r.bottom > r.top {
                let top = (r.top as f32 / ppp).max(0.0);
                let bottom = (h - r.bottom as f32 / ppp).max(0.0);
                return (top, bottom);
            }
        }
        // sem informação do sistema: margem segura padrão
        (30.0, 28.0)
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = ctx;
        (0.0, 0.0)
    }
}

// ---------------------------------------------------------------- entrada

/// Abre a janela (desktop) ou a activity (Android).
pub fn start(options: eframe::NativeOptions) -> Result<(), eframe::Error> {
    eframe::run_native(
        "OpenCode Clone",
        options,
        Box::new(|cc| Ok(Box::new(OpenCodeApp::new(cc)) as Box<dyn eframe::App>)),
    )
}

#[cfg(target_os = "android")]
#[no_mangle]
fn android_main(app: android_activity::AndroidApp) {
    use winit::platform::android::EventLoopBuilderExtAndroid;
    ANDROID.with(|a| *a.borrow_mut() = Some(app.clone()));
    let options = eframe::NativeOptions {
        event_loop_builder: Some(Box::new(move |builder| {
            builder.with_android_app(app);
        })),
        ..Default::default()
    };
    let _ = start(options);
}

#[allow(dead_code)]
const _UNUSED: Color32 = Color32::TRANSPARENT;
