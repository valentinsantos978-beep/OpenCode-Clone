//! Mini-jogos para jogar enquanto o agente trabalha.
use eframe::egui::{self, Button, Color32, Key, Rect, RichText, Sense, Ui, Vec2};
use std::collections::VecDeque;

// ---------------------------------------------------------------- Snake
const GRID: i32 = 16;

pub struct Snake {
    body: VecDeque<(i32, i32)>,
    dir: (i32, i32),
    next: (i32, i32),
    food: (i32, i32),
    timer: f64,
    pub score: u32,
    over: bool,
    rng: u64,
}

impl Snake {
    pub fn new() -> Self {
        let mut s = Self {
            body: [(8, 8), (7, 8), (6, 8)].into_iter().collect(),
            dir: (1, 0),
            next: (1, 0),
            food: (0, 0),
            timer: 0.0,
            score: 0,
            over: false,
            rng: 0x9E37_79B9_7F4A_7C15,
        };
        s.place_food();
        s
    }

    fn rand(&mut self) -> u64 {
        let mut x = self.rng;
        x ^= x << 13;
        x ^= x >> 7;
        x ^= x << 17;
        self.rng = x;
        x
    }

    fn place_food(&mut self) {
        loop {
            let x = (self.rand() % GRID as u64) as i32;
            let y = (self.rand() % GRID as u64) as i32;
            if !self.body.contains(&(x, y)) {
                self.food = (x, y);
                return;
            }
        }
    }

    pub fn turn(&mut self, d: (i32, i32)) {
        // impede inverter de 180 graus
        if (d.0 + self.dir.0, d.1 + self.dir.1) == (0, 0) {
            return;
        }
        self.next = d;
    }

    fn update(&mut self, dt: f64) {
        if self.over {
            return;
        }
        self.timer += dt;
        if self.timer < 0.14 {
            return;
        }
        self.timer = 0.0;
        self.dir = self.next;
        let h = *self.body.front().unwrap();
        let nh = (h.0 + self.dir.0, h.1 + self.dir.1);
        if nh.0 < 0 || nh.1 < 0 || nh.0 >= GRID || nh.1 >= GRID || self.body.contains(&nh) {
            self.over = true;
            return;
        }
        self.body.push_front(nh);
        if nh == self.food {
            self.score += 10;
            self.place_food();
        } else {
            self.body.pop_back();
        }
    }

    pub fn ui(&mut self, ui: &mut Ui, dt: f64) {
        ui.label(RichText::new(format!("🐍 Pontos: {}", self.score)).size(18.0));
        ui.input(|i| {
            if i.key_pressed(Key::ArrowUp) {
                self.turn((0, -1));
            }
            if i.key_pressed(Key::ArrowDown) {
                self.turn((0, 1));
            }
            if i.key_pressed(Key::ArrowLeft) {
                self.turn((-1, 0));
            }
            if i.key_pressed(Key::ArrowRight) {
                self.turn((1, 0));
            }
        });
        self.update(dt);

        let size = ui.available_width().min(340.0);
        let (rect, _) = ui.allocate_exact_size(Vec2::splat(size), Sense::hover());
        let painter = ui.painter_at(rect);
        painter.rect_filled(rect, 8.0, Color32::from_rgb(12, 26, 22));
        let cell = size / GRID as f32;
        let cr = |x: i32, y: i32| {
            Rect::from_min_size(
                rect.min + Vec2::new(x as f32 * cell, y as f32 * cell),
                Vec2::splat(cell - 1.0),
            )
        };
        painter.rect_filled(cr(self.food.0, self.food.1), 4.0, Color32::from_rgb(255, 80, 90));
        for (k, &(x, y)) in self.body.iter().enumerate() {
            let c = if k == 0 {
                Color32::from_rgb(140, 255, 170)
            } else {
                Color32::from_rgb(40, 200, 110)
            };
            painter.rect_filled(cr(x, y), 3.0, c);
        }

        if self.over {
            ui.label(RichText::new("💥 Fim de jogo!").color(Color32::RED).size(20.0));
            if ui.button("Jogar de novo").clicked() {
                *self = Snake::new();
            }
        }

        ui.add_space(6.0);
        ui.horizontal(|ui| {
            ui.add_space(size / 2.0 - 60.0);
            if ui.add_sized([60.0, 44.0], Button::new("▲")).clicked() {
                self.turn((0, -1));
            }
        });
        ui.horizontal(|ui| {
            ui.add_space(size / 2.0 - 120.0);
            if ui.add_sized([60.0, 44.0], Button::new("◀")).clicked() {
                self.turn((-1, 0));
            }
            if ui.add_sized([60.0, 44.0], Button::new("▼")).clicked() {
                self.turn((0, 1));
            }
            if ui.add_sized([60.0, 44.0], Button::new("▶")).clicked() {
                self.turn((1, 0));
            }
        });
    }
}

// ---------------------------------------------------------------- Jogo da velha
pub struct TicTac {
    board: [u8; 9],
    over: bool,
    msg: String,
}

impl TicTac {
    pub fn new() -> Self {
        Self { board: [0; 9], over: false, msg: "Sua vez (X)".into() }
    }

    fn winner(b: &[u8; 9]) -> u8 {
        const LINES: [[usize; 3]; 8] = [
            [0, 1, 2],
            [3, 4, 5],
            [6, 7, 8],
            [0, 3, 6],
            [1, 4, 7],
            [2, 5, 8],
            [0, 4, 8],
            [2, 4, 6],
        ];
        for l in LINES {
            let v = b[l[0]];
            if v != 0 && v == b[l[1]] && v == b[l[2]] {
                return v;
            }
        }
        0
    }

    // IA perfeita (minimax). 2 = IA, 1 = humano.
    fn minimax(b: &mut [u8; 9], ai: bool, depth: i32) -> i32 {
        let w = Self::winner(b);
        if w == 2 {
            return 10 - depth;
        }
        if w == 1 {
            return depth - 10;
        }
        if b.iter().all(|&c| c != 0) {
            return 0;
        }
        let mut best = if ai { i32::MIN } else { i32::MAX };
        for i in 0..9 {
            if b[i] == 0 {
                b[i] = if ai { 2 } else { 1 };
                let s = Self::minimax(b, !ai, depth + 1);
                b[i] = 0;
                best = if ai { best.max(s) } else { best.min(s) };
            }
        }
        best
    }

    fn ai_move(&mut self) {
        let mut best: (i32, Option<usize>) = (i32::MIN, None);
        for i in 0..9 {
            if self.board[i] == 0 {
                self.board[i] = 2;
                let s = Self::minimax(&mut self.board, false, 1);
                self.board[i] = 0;
                if s > best.0 {
                    best = (s, Some(i));
                }
            }
        }
        if let Some(i) = best.1 {
            self.board[i] = 2;
        }
    }

    fn check(&mut self) {
        let w = Self::winner(&self.board);
        if w == 1 {
            self.msg = "Você venceu! 🎉".into();
            self.over = true;
        } else if w == 2 {
            self.msg = "A IA venceu 🤖".into();
            self.over = true;
        } else if self.board.iter().all(|&c| c != 0) {
            self.msg = "Empate 🤝".into();
            self.over = true;
        }
    }

    pub fn ui(&mut self, ui: &mut Ui) {
        ui.label(RichText::new(self.msg.clone()).size(18.0));
        for r in 0..3 {
            ui.horizontal(|ui| {
                for c in 0..3 {
                    let i = r * 3 + c;
                    let t = match self.board[i] {
                        1 => "X",
                        2 => "O",
                        _ => " ",
                    };
                    let btn = Button::new(RichText::new(t).size(36.0));
                    if ui.add_sized([90.0, 90.0], btn).clicked() && !self.over && self.board[i] == 0 {
                        self.board[i] = 1;
                        self.check();
                        if !self.over {
                            self.ai_move();
                            self.check();
                            if !self.over {
                                self.msg = "Sua vez (X)".into();
                            }
                        }
                    }
                }
            });
        }
        if ui.button("Reiniciar").clicked() {
            *self = TicTac::new();
        }
    }
}

// ---------------------------------------------------------------- Teste de reação
#[derive(Clone, Copy)]
enum Phase {
    Idle,
    Waiting { start: f64, delay: f64 },
    Ready { at: f64 },
    Done(f64),
    Early,
}

pub struct Reaction {
    phase: Phase,
    best: Option<f64>,
    seed: u64,
}

impl Reaction {
    pub fn new() -> Self {
        Self { phase: Phase::Idle, best: None, seed: 0xDEAD_BEEF_1234_5678 }
    }

    fn rand_unit(&mut self) -> f64 {
        let mut x = self.seed;
        x ^= x << 13;
        x ^= x >> 7;
        x ^= x << 17;
        self.seed = x;
        (x % 1000) as f64 / 1000.0
    }

    pub fn ui(&mut self, ui: &mut Ui, now: f64) {
        if let Phase::Waiting { start, delay } = self.phase {
            if now - start >= delay {
                self.phase = Phase::Ready { at: now };
            }
        }
        let (text, color) = match self.phase {
            Phase::Idle => ("Toque para começar".to_string(), Color32::from_rgb(60, 60, 95)),
            Phase::Waiting { .. } => ("Espere ficar verde...".to_string(), Color32::from_rgb(160, 50, 60)),
            Phase::Ready { .. } => ("TOQUE AGORA!".to_string(), Color32::from_rgb(40, 200, 90)),
            Phase::Done(ms) => (format!("{ms:.0} ms\ntoque para repetir"), Color32::from_rgb(50, 90, 170)),
            Phase::Early => ("Cedo demais!\ntoque para repetir".to_string(), Color32::from_rgb(200, 120, 30)),
        };
        if let Some(b) = self.best {
            ui.label(format!("Melhor tempo: {b:.0} ms"));
        }
        let w = ui.available_width().min(340.0);
        let btn = Button::new(RichText::new(text).size(22.0)).fill(color);
        if ui.add_sized([w, 260.0], btn).clicked() {
            match self.phase {
                Phase::Waiting { .. } => self.phase = Phase::Early,
                Phase::Ready { at } => {
                    let ms = (now - at) * 1000.0;
                    self.best = Some(self.best.map_or(ms, |b| b.min(ms)));
                    self.phase = Phase::Done(ms);
                }
                _ => {
                    let delay = 1.5 + self.rand_unit() * 3.0;
                    self.phase = Phase::Waiting { start: now, delay };
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Memória
const SYMS: [&str; 8] = ["🍎", "🍌", "🍇", "🍓", "🍒", "🍍", "🥝", "🍉"];

pub struct Memory {
    cards: Vec<&'static str>,
    open: Vec<usize>,
    matched: [bool; 16],
    wait_until: f64,
    moves: u32,
    seed: u64,
}

impl Memory {
    pub fn new(seed: u64) -> Self {
        let mut m = Self {
            cards: Vec::new(),
            open: Vec::new(),
            matched: [false; 16],
            wait_until: 0.0,
            moves: 0,
            seed: seed | 1,
        };
        let mut deck: Vec<&'static str> = SYMS.iter().chain(SYMS.iter()).copied().collect();
        for i in (1..deck.len()).rev() {
            let j = (m.rand() % (i as u64 + 1)) as usize;
            deck.swap(i, j);
        }
        m.cards = deck;
        m
    }

    fn rand(&mut self) -> u64 {
        let mut x = self.seed;
        x ^= x << 13;
        x ^= x >> 7;
        x ^= x << 17;
        self.seed = x;
        x
    }

    pub fn ui(&mut self, ui: &mut Ui, now: f64) {
        if self.open.len() == 2 && now >= self.wait_until {
            let (a, b) = (self.open[0], self.open[1]);
            if self.cards[a] == self.cards[b] {
                self.matched[a] = true;
                self.matched[b] = true;
            }
            self.open.clear();
            self.moves += 1;
        }
        let won = self.matched.iter().all(|&m| m);
        ui.label(format!("Jogadas: {}", self.moves));
        if won {
            ui.label(RichText::new("🏆 Você venceu!").size(20.0));
        }
        for r in 0..4 {
            ui.horizontal(|ui| {
                for c in 0..4 {
                    let i = r * 4 + c;
                    let shown = self.open.contains(&i) || self.matched[i];
                    let text = if shown { self.cards[i] } else { "❔" };
                    let fill = if self.matched[i] {
                        Color32::from_rgb(40, 120, 70)
                    } else {
                        Color32::from_rgb(50, 50, 95)
                    };
                    let btn = Button::new(RichText::new(text).size(26.0)).fill(fill);
                    if ui.add_sized([68.0, 68.0], btn).clicked() && !shown && self.open.len() < 2 {
                        self.open.push(i);
                        if self.open.len() == 2 {
                            self.wait_until = now + 0.8;
                        }
                    }
                }
            });
        }
        if ui.button("Novo jogo").clicked() {
            let s = self.seed.wrapping_add((now * 1000.0) as u64).wrapping_mul(2654435761);
            *self = Memory::new(s);
        }
    }
}
