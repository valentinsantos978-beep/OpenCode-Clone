//! OpenCode Clone — interface egui (tema Material 3) para Android e desktop.
mod games;
mod theme;

use eframe::egui::{self, Color32, RichText};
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

        // Otimização de bateria: só redesenha em 60 fps quando algo se move
        // (jogo ou aguardando resposta). Senão acorda a cada 500 ms.
        if self.pending.is_some() || self.tab == Tab::Games {
            ctx.request_repaint();
        } else {
            ctx.request_repaint_after(Duration::from_millis(500));
        }

        egui::TopBottomPanel::top("top")
            .frame(egui::Frame::none().fill(theme::SURFACE).inner_margin(egui::Margin { left: 16.0, right: 16.0, top: 14.0, bottom: 8.0 }))
            .show(ctx, |ui| {
                ui.horizontal(|ui| {
                    ui.label(RichText::new("OpenCode").size(28.0).strong().color(theme::PRIMARY));
                    egui::Frame::none()
                        .fill(theme::SECONDARY_CONTAINER)
                        .rounding(egui::Rounding::same(16.0))
                        .inner_margin(egui::Margin::symmetric(12.0, 4.0))
                        .show(ui, |ui| {
                            ui.label(RichText::new(self.current().name).color(theme::ON_PRIMARY_CONTAINER));
                        });
                });
                if let Some((text, t0)) = &self.toast {
                    if now - t0 < 3.0 {
                        ui.label(RichText::new(text.as_str()).color(theme::TERTIARY));
                    }
                }
            });

        egui::TopBottomPanel::bottom("nav")
            .frame(egui::Frame::none().fill(theme::SURFACE_CONTAINER).inner_margin(egui::Margin::symmetric(8.0, 6.0)))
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
            .frame(egui::Frame::none().fill(theme::SURFACE).inner_margin(egui::Margin::symmetric(14.0, 8.0)))
            .show(ctx, |ui| match self.tab {
                Tab::Chat => self.chat_tab(ui),
                Tab::Providers => self.providers_tab(ui),
                Tab::Games => self.games_tab(ui, dt),
                Tab::About => self.about_tab(ui),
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
        theme::title(ui, "Conversa");
        ui.label(RichText::new(format!("{} · {}", p.name, model)).color(theme::ON_SURFACE_VARIANT));
        ui.add_space(4.0);

        let h = (ui.available_height() - 72.0).max(120.0);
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
                    ui.horizontal(|ui| {
                        ui.spinner();
                        ui.label(RichText::new("Pensando...").color(theme::ON_SURFACE_VARIANT));
                    });
                }
            });

        ui.add_space(6.0);
        ui.horizontal(|ui| {
            let edit = egui::TextEdit::singleline(&mut self.input)
                .hint_text("Digite sua mensagem")
                .desired_width(ui.available_width() - 120.0);
            let resp = ui.add(edit);
            let enter = resp.lost_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter));
            let clicked = theme::button(ui, "Enviar", Btn::Filled, egui::vec2(104.0, 52.0)).clicked();
            if clicked || enter {
                self.send();
            }
        });
    }

    fn providers_tab(&mut self, ui: &mut egui::Ui) {
        theme::title(ui, "Provedores");
        ui.add(
            egui::TextEdit::singleline(&mut self.search)
                .hint_text(format!("Buscar entre {} provedores...", providers::ALL.len()))
                .desired_width(f32::INFINITY),
        );
        let q = self.search.to_lowercase();
        let list: Vec<usize> = (0..providers::ALL.len())
            .filter(|&i| {
                let p = &providers::ALL[i];
                q.is_empty() || p.name.to_lowercase().contains(&q) || p.category.to_lowercase().contains(&q)
            })
            .collect();
        ui.label(RichText::new(format!("{} resultados", list.len())).color(theme::ON_SURFACE_VARIANT));

        let mut chosen = None;
        egui::ScrollArea::vertical().max_height(230.0).show(ui, |ui| {
            for &i in &list {
                let p = providers::ALL[i];
                let label = format!("{}  ·  {}", p.name, p.category);
                if ui.selectable_label(i == self.provider_idx, label).clicked() {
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
        theme::card(theme::SURFACE_CONTAINER).show(ui, |ui| {
            ui.label(RichText::new(p.name).size(22.0).strong());
            ui.label(
                RichText::new(format!(
                    "Tipo: {:?} · Endpoint: {}",
                    p.kind,
                    if p.base_url.is_empty() { "-" } else { p.base_url }
                ))
                .color(theme::ON_SURFACE_VARIANT)
                .small(),
            );
            if p.id == "custom" {
                ui.add(
                    egui::TextEdit::singleline(&mut self.custom_base)
                        .hint_text("URL base (ex: http://192.168.0.10:11434/v1)")
                        .desired_width(f32::INFINITY),
                );
                ui.add(
                    egui::TextEdit::singleline(&mut self.custom_model)
                        .hint_text("Nome do modelo")
                        .desired_width(f32::INFINITY),
                );
            }
            let has_key = !self.key_for_current().is_empty();
            let status = if has_key {
                RichText::new("✔ chave salva").color(Color32::from_rgb(140, 230, 160))
            } else if p.key_required {
                RichText::new("✖ API key obrigatória").color(theme::TERTIARY)
            } else {
                RichText::new("API key opcional").color(theme::ON_SURFACE_VARIANT)
            };
            ui.label(status);
            ui.add(
                egui::TextEdit::singleline(&mut self.key_input)
                    .password(true)
                    .hint_text("Cole a API key aqui")
                    .desired_width(f32::INFINITY),
            );
            ui.horizontal_wrapped(|ui| {
                if theme::button(ui, "Salvar", Btn::Filled, egui::vec2(0.0, 44.0)).clicked() {
                    let key = self.key_input.trim().to_string();
                    if !key.is_empty() {
                        self.keys.insert(p.id.to_string(), key);
                        self.key_input.clear();
                        self.show_toast(format!("Chave de {} salva", p.name));
                    }
                }
                if theme::button(ui, "Remover", Btn::Outlined, egui::vec2(0.0, 44.0)).clicked() {
                    self.keys.remove(p.id);
                    self.show_toast("Chave removida");
                }
                if theme::button(ui, "Usar no chat", Btn::Tonal, egui::vec2(0.0, 44.0)).clicked() {
                    self.tab = Tab::Chat;
                }
            });
        });
    }

    fn games_tab(&mut self, ui: &mut egui::Ui, dt: f64) {
        theme::title(ui, "Mini-jogos");
        ui.label(RichText::new("Divirta-se enquanto o agente trabalha 😄").color(theme::ON_SURFACE_VARIANT));
        ui.horizontal_wrapped(|ui| {
            let list = [
                (GameKind::Snake, "🐍 Snake"),
                (GameKind::TicTac, "❌ Velha"),
                (GameKind::Reaction, "⚡ Reação"),
                (GameKind::Memory, "🧠 Memória"),
            ];
            for (g, label) in list {
                if ui.selectable_label(self.game == g, label).clicked() {
                    self.game = g;
                }
            }
        });
        ui.add_space(4.0);
        theme::card(theme::SURFACE_CONTAINER).show(ui, |ui| {
            egui::ScrollArea::vertical().show(ui, |ui| match self.game {
                GameKind::Snake => self.snake.ui(ui, dt),
                GameKind::TicTac => self.tictac.ui(ui),
                GameKind::Reaction => self.reaction.ui(ui, self.now),
                GameKind::Memory => self.memory.ui(ui, self.now),
            });
        });
    }

    fn about_tab(&mut self, ui: &mut egui::Ui) {
        theme::title(ui, "Sobre");
        theme::card(theme::SURFACE_CONTAINER).show(ui, |ui| {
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
            ui.label("• Mini-jogos: Snake, Jogo da Velha, Teste de Reação e Memória.");
        });
        ui.add_space(8.0);
        theme::card(theme::SECONDARY_CONTAINER).show(ui, |ui| {
            ui.label(RichText::new("Build automático").strong().color(theme::ON_PRIMARY_CONTAINER));
            ui.label("O APK é gerado pelo GitHub Actions a cada push. Baixe em Actions → Artifacts.");
        });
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
    let options = eframe::NativeOptions {
        event_loop_builder: Some(Box::new(move |builder| {
            builder.with_android_app(app);
        })),
        ..Default::default()
    };
    let _ = start(options);
}
