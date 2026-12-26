//! Mini-jogos pensados para toque: deslizar na tela, botões grandes,
//! tabuleiro que se adapta à largura do celular.
use eframe::egui::{self, vec2, Align2, Button, Color32, FontId, Key, Pos2, Rect, Response, RichText, Rounding, Sense, Ui, Vec2};
use std::collections::VecDeque;

fn xorshift(s: &mut u64) -> u64 {
    let mut x = *s;
    x ^= x << 13;
    x ^= x >> 7;
    x ^= x << 17;
    *s = x;
    x
}

/// Tamanho do tabuleiro: usa a largura disponível, com teto.
fn board_size(ui: &Ui, max: f32) -> f32 {
    ui.available_width().min(max).max(200.0)
}

/// Detecta deslizar: devolve a direção quando o arrasto passa do limiar.
#[derive(Default)]
pub struct Swipe {
    acc: Vec2,
}

impl Swipe {
    pub fn feed(&mut self, resp: &Response) -> Option<(i32, i32)> {
        if resp.drag_started() {
            self.acc = Vec2::ZERO;
        }
        if resp.dragged() {
            self.acc += resp.drag_delta();
        }
        if self.acc.x.abs().max(self.acc.y.abs()) >= 22.0 {
            let d = if self.acc.x.abs() > self.acc.y.abs() {
                (self.acc.x.signum() as i32, 0)
            } else {
                (0, self.acc.y.signum() as i32)
            };
            self.acc = Vec2::ZERO;
            return Some(d);
        }
        None
    }
}

fn dpad(ui: &mut Ui, mut on: impl FnMut(i32, i32)) {
    let bs = vec2(84.0, 56.0);
    ui.vertical_centered(|ui| {
        if ui.add_sized(bs, Button::new(RichText::new("▲").size(22.0))).clicked() {
            on(0, -1);
        }
        ui.horizontal(|ui| {
            if ui.add_sized(bs, Button::new(RichText::new("◀").size(22.0))).clicked() {
                on(-1, 0);
            }
            if ui.add_sized(bs, Button::new(RichText::new("▼").size(22.0))).clicked() {
                on(0, 1);
            }
            if ui.add_sized(bs, Button::new(RichText::new("▶").size(22.0))).clicked() {
                on(1, 0);
            }
        });
    });
}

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
    swipe: Swipe,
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
            swipe: Swipe::default(),
        };
        s.place_food();
        s
    }

    fn place_food(&mut self) {
        loop {
            let x = (xorshift(&mut self.rng) % GRID as u64) as i32;
            let y = (xorshift(&mut self.rng) % GRID as u64) as i32;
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
        // acelera conforme a pontuação sobe
        let step = (0.16 - self.score as f64 * 0.0008).max(0.075);
        if self.timer < step {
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
        ui.label(RichText::new(format!("🐍 Pontos: {}", self.score)).size(22.0).strong());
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

        let size = board_size(ui, 380.0);
        let (rect, resp) = ui.allocate_exact_size(Vec2::splat(size), Sense::drag());
        if let Some(d) = self.swipe.feed(&resp) {
            self.turn(d);
        }
        self.update(dt);

        let painter = ui.painter_at(rect);
        painter.rect_filled(rect, 14.0, Color32::from_rgb(0x1D, 0x1B, 0x20));
        let cell = size / GRID as f32;
        let cr = |x: i32, y: i32| {
            Rect::from_min_size(
                rect.min + Vec2::new(x as f32 * cell, y as f32 * cell),
                Vec2::splat(cell - 1.5),
            )
        };
        painter.rect_filled(cr(self.food.0, self.food.1), 6.0, Color32::from_rgb(0xF2, 0xB8, 0xB5));
        for (k, &(x, y)) in self.body.iter().enumerate() {
            let c = if k == 0 {
                Color32::from_rgb(0xD0, 0xBC, 0xFF)
            } else {
                Color32::from_rgb(0x7F, 0x67, 0xBE)
            };
            painter.rect_filled(cr(x, y), 4.0, c);
        }

        if self.over {
            ui.label(RichText::new("💥 Fim de jogo!").color(Color32::from_rgb(0xF2, 0xB8, 0xB5)).size(20.0));
            if ui.add(Button::new("Jogar de novo").min_size(vec2(200.0, 52.0))).clicked() {
                *self = Snake::new();
            }
        } else {
            ui.label(RichText::new("Deslize na tela para virar").size(13.0).color(Color32::GRAY));
        }
        ui.add_space(6.0);
        dpad(ui, |x, y| self.turn((x, y)));
    }
}

// ---------------------------------------------------------------- 2048
pub struct Game2048 {
    board: [[u32; 4]; 4],
    score: u32,
    over: bool,
    rng: u64,
    swipe: Swipe,
}

/// Posições de cada linha/coluna na ordem em que os blocos deslizam.
fn line_positions(dir: (i32, i32)) -> Vec<[(usize, usize); 4]> {
    let mut out = Vec::with_capacity(4);
    for i in 0..4usize {
        let idx: [usize; 4] = if dir.0 < 0 || dir.1 < 0 { [0, 1, 2, 3] } else { [3, 2, 1, 0] };
        let line = if dir.0 != 0 { idx.map(|k| (i, k)) } else { idx.map(|k| (k, i)) };
        out.push(line);
    }
    out
}

/// Desliza e junta uma linha. Retorna a nova linha e os pontos ganhos.
fn slide(v: [u32; 4]) -> ([u32; 4], u32) {
    let nums: Vec<u32> = v.iter().copied().filter(|&x| x != 0).collect();
    let mut out = [0u32; 4];
    let mut gain = 0;
    let (mut i, mut n) = (0usize, 0usize);
    while i < nums.len() {
        if i + 1 < nums.len() && nums[i] == nums[i + 1] {
            let s = nums[i] * 2;
            out[n] = s;
            gain += s;
            i += 2;
        } else {
            out[n] = nums[i];
            i += 1;
        }
        n += 1;
    }
    (out, gain)
}

fn hex(h: u32) -> Color32 {
    Color32::from_rgb((h >> 16) as u8, (h >> 8) as u8, h as u8)
}

impl Game2048 {
    pub fn new() -> Self {
        let mut g = Self {
            board: [[0; 4]; 4],
            score: 0,
            over: false,
            rng: 0xC0FF_EE12_3456_789B,
            swipe: Swipe::default(),
        };
        g.spawn();
        g.spawn();
        g
    }

    fn spawn(&mut self) {
        let empty: Vec<(usize, usize)> = (0..16)
            .map(|i| (i / 4, i % 4))
            .filter(|&(r, c)| self.board[r][c] == 0)
            .collect();
        if empty.is_empty() {
            return;
        }
        let k = xorshift(&mut self.rng) as usize % empty.len();
        let (r, c) = empty[k];
        self.board[r][c] = if xorshift(&mut self.rng) % 10 == 0 { 4 } else { 2 };
    }

    fn can_move(&self) -> bool {
        for r in 0..4 {
            for c in 0..4 {
                let v = self.board[r][c];
                if v == 0 {
                    return true;
                }
                if c + 1 < 4 && self.board[r][c + 1] == v {
                    return true;
                }
                if r + 1 < 4 && self.board[r + 1][c] == v {
                    return true;
                }
            }
        }
        false
    }

    pub fn shift(&mut self, dir: (i32, i32)) {
        if self.over {
            return;
        }
        let mut moved = false;
        let mut gain = 0;
        for line in line_positions(dir) {
            let vals = line.map(|(r, c)| self.board[r][c]);
            let (out, g) = slide(vals);
            gain += g;
            for (i, &(r, c)) in line.iter().enumerate() {
                if self.board[r][c] != out[i] {
                    moved = true;
                }
                self.board[r][c] = out[i];
            }
        }
        if moved {
            self.score += gain;
            self.spawn();
            if !self.can_move() {
                self.over = true;
            }
        }
    }

    pub fn ui(&mut self, ui: &mut Ui) {
        ui.label(RichText::new(format!("🔢 2048 · Pontos: {}", self.score)).size(22.0).strong());
        ui.input(|i| {
            if i.key_pressed(Key::ArrowUp) {
                self.shift((0, -1));
            }
            if i.key_pressed(Key::ArrowDown) {
                self.shift((0, 1));
            }
            if i.key_pressed(Key::ArrowLeft) {
                self.shift((-1, 0));
            }
            if i.key_pressed(Key::ArrowRight) {
                self.shift((1, 0));
            }
        });

        let size = board_size(ui, 380.0);
        let (rect, resp) = ui.allocate_exact_size(Vec2::splat(size), Sense::drag());
        if let Some(d) = self.swipe.feed(&resp) {
            self.shift(d);
        }

        let painter = ui.painter_at(rect);
        painter.rect_filled(rect, 16.0, hex(0x1D1B20));
        let gap = 8.0;
        let cell = (size - gap * 5.0) / 4.0;
        const COLORS: [u32; 12] = [
            0x2B2930, 0xEADDFF, 0xE8DEF8, 0xD0BCFF, 0xB69DF8, 0x9A82DB, 0x7F67BE, 0x6750A4,
            0x4F378B, 0xEFB8C8, 0xF2B8B5, 0xFFD8E4,
        ];
        for r in 0..4 {
            for c in 0..4 {
                let v = self.board[r][c];
                let k = if v == 0 { 0 } else { (v.trailing_zeros() as usize + 1).min(11) };
                let pos = rect.min + vec2(gap + c as f32 * (cell + gap), gap + r as f32 * (cell + gap));
                let tile = Rect::from_min_size(pos, Vec2::splat(cell));
                painter.rect_filled(tile, 12.0, hex(COLORS[k]));
                if v != 0 {
                    let fg = if k <= 2 { hex(0x322F35) } else { hex(0x1C1B1F) };
                    let size = if v >= 1000 { 20.0 } else { 28.0 };
                    painter.text(
                        tile.center(),
                        Align2::CENTER_CENTER,
                        v.to_string(),
                        FontId::proportional(size),
                        fg,
                    );
                }
            }
        }

        if self.over {
            ui.label(RichText::new("Fim de jogo!").color(Color32::from_rgb(0xF2, 0xB8, 0xB5)).size(20.0));
        } else {
            ui.label(RichText::new("Deslize para juntar os números iguais").size(13.0).color(Color32::GRAY));
        }
        ui.add_space(6.0);
        if ui.add(Button::new("Novo jogo").min_size(vec2(200.0, 52.0))).clicked() {
            *self = Game2048::new();
        }
        dpad(ui, |x, y| self.shift((x, y)));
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
        ui.label(RichText::new(self.msg.clone()).size(20.0).strong());
        let size = board_size(ui, 360.0);
        let cell = (size - 16.0) / 3.0;
        ui.spacing_mut().item_spacing = vec2(8.0, 8.0);
        for r in 0..3 {
            ui.horizontal(|ui| {
                for c in 0..3 {
                    let i = r * 3 + c;
                    let t = match self.board[i] {
                        1 => "X",
                        2 => "O",
                        _ => " ",
                    };
                    let btn = Button::new(RichText::new(t).size(cell * 0.45)).min_size(vec2(cell, cell));
                    if ui.add(btn).clicked() && !self.over && self.board[i] == 0 {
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
        ui.add_space(6.0);
        if ui.add(Button::new("Reiniciar").min_size(vec2(200.0, 52.0))).clicked() {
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

    pub fn ui(&mut self, ui: &mut Ui, now: f64) {
        if let Phase::Waiting { start, delay } = self.phase {
            if now - start >= delay {
                self.phase = Phase::Ready { at: now };
            }
        }
        let (text, color) = match self.phase {
            Phase::Idle => ("Toque para começar".to_string(), Color32::from_rgb(0x4A, 0x44, 0x58)),
            Phase::Waiting { .. } => ("Espere ficar verde...".to_string(), Color32::from_rgb(0x8C, 0x1D, 0x18)),
            Phase::Ready { .. } => ("TOQUE AGORA!".to_string(), Color32::from_rgb(0x1E, 0x7A, 0x3E)),
            Phase::Done(ms) => (format!("{ms:.0} ms\ntoque para repetir"), Color32::from_rgb(0x4F, 0x37, 0x8B)),
            Phase::Early => ("Cedo demais!\ntoque para repetir".to_string(), Color32::from_rgb(0x8A, 0x5A, 0x00)),
        };
        if let Some(b) = self.best {
            ui.label(RichText::new(format!("Melhor tempo: {b:.0} ms")).size(16.0));
        }
        let w = ui.available_width().min(460.0);
        let btn = Button::new(RichText::new(text).size(24.0)).fill(color).rounding(Rounding::same(28.0));
        if ui.add_sized([w, (ui.available_height()).clamp(260.0, 420.0)], btn).clicked() {
            match self.phase {
                Phase::Waiting { .. } => self.phase = Phase::Early,
                Phase::Ready { at } => {
                    let ms = (now - at) * 1000.0;
                    self.best = Some(self.best.map_or(ms, |b| b.min(ms)));
                    self.phase = Phase::Done(ms);
                }
                _ => {
                    let u = (xorshift(&mut self.seed) % 1000) as f64 / 1000.0;
                    self.phase = Phase::Waiting { start: now, delay: 1.5 + u * 3.0 };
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
            let j = (xorshift(&mut m.seed) % (i as u64 + 1)) as usize;
            deck.swap(i, j);
        }
        m.cards = deck;
        m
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
        ui.label(RichText::new(format!("Jogadas: {}", self.moves)).size(16.0));
        if won {
            ui.label(RichText::new("🏆 Você venceu!").size(20.0));
        }
        let size = board_size(ui, 380.0);
        let gap = 8.0;
        let cell = (size - gap * 3.0) / 4.0;
        ui.spacing_mut().item_spacing = vec2(gap, gap);
        for r in 0..4 {
            ui.horizontal(|ui| {
                for c in 0..4 {
                    let i = r * 4 + c;
                    let shown = self.open.contains(&i) || self.matched[i];
                    let text = if shown { self.cards[i] } else { "❔" };
                    let fill = if self.matched[i] {
                        Color32::from_rgb(0x2E, 0x6B, 0x46)
                    } else if shown {
                        Color32::from_rgb(0x4F, 0x37, 0x8B)
                    } else {
                        Color32::from_rgb(0x36, 0x34, 0x3B)
                    };
                    let btn = Button::new(RichText::new(text).size(cell * 0.42))
                        .fill(fill)
                        .rounding(Rounding::same(16.0))
                        .min_size(vec2(cell, cell));
                    if ui.add(btn).clicked() && !shown && self.open.len() < 2 {
                        self.open.push(i);
                        if self.open.len() == 2 {
                            self.wait_until = now + 0.8;
                        }
                    }
                }
            });
        }
        ui.add_space(6.0);
        if ui.add(Button::new("Novo jogo").min_size(vec2(200.0, 52.0))).clicked() {
            let s = self.seed.wrapping_add((now * 1000.0) as u64).wrapping_mul(2654435761);
            *self = Memory::new(s);
        }
        let _ = Pos2::ZERO;
    }
}
