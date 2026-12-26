//! Cliente de chat HTTP (bloqueante; o app chama dentro de uma thread).
use crate::providers::Kind;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::time::Duration;

#[derive(Clone, Debug, Serialize, Deserialize)]
pub struct Msg {
    pub role: String,
    pub content: String,
}

/// Envia o histórico e devolve o texto da resposta.
pub fn complete(kind: Kind, base_url: &str, model: &str, key: &str, msgs: &[Msg]) -> Result<String, String> {
    match kind {
        Kind::Demo => Ok(demo(msgs)),
        Kind::OpenAi => openai(base_url, model, key, msgs),
        Kind::Anthropic => anthropic(base_url, model, key, msgs),
    }
}

fn agent() -> ureq::Agent {
    ureq::AgentBuilder::new().timeout(Duration::from_secs(90)).build()
}

fn demo(msgs: &[Msg]) -> String {
    let last = msgs.iter().rev().find(|m| m.role == "user").map(|m| m.content.as_str()).unwrap_or("");
    format!(
        "(Modo demo) Você disse: \"{last}\".\n\nEscolha um provedor na aba Provedores, cole a API key e as respostas virão de verdade."
    )
}

fn http_err(e: ureq::Error) -> String {
    match e {
        ureq::Error::Status(code, resp) => {
            let body = resp.into_string().unwrap_or_default();
            let short: String = body.chars().take(300).collect();
            format!("HTTP {code}: {short}")
        }
        ureq::Error::Transport(t) => format!("Falha de rede: {t}"),
    }
}

fn openai(base: &str, model: &str, key: &str, msgs: &[Msg]) -> Result<String, String> {
    let url = format!("{}/chat/completions", base.trim_end_matches('/'));
    let body = json!({ "model": model, "messages": msgs, "stream": false });
    let mut req = agent().post(&url).set("Content-Type", "application/json");
    if !key.is_empty() {
        req = req.set("Authorization", &format!("Bearer {key}"));
    }
    let v: Value = req
        .send_json(body)
        .map_err(http_err)?
        .into_json()
        .map_err(|e| e.to_string())?;
    v["choices"][0]["message"]["content"]
        .as_str()
        .map(str::to_string)
        .ok_or_else(|| format!("Resposta inesperada: {v}"))
}

fn anthropic(base: &str, model: &str, key: &str, msgs: &[Msg]) -> Result<String, String> {
    let url = format!("{}/messages", base.trim_end_matches('/'));
    let system: String = msgs
        .iter()
        .filter(|m| m.role == "system")
        .map(|m| m.content.as_str())
        .collect::<Vec<_>>()
        .join("\n");
    let convo: Vec<&Msg> = msgs.iter().filter(|m| m.role != "system").collect();
    let mut body = json!({ "model": model, "max_tokens": 1024, "messages": convo });
    if !system.is_empty() {
        body["system"] = json!(system);
    }
    let v: Value = agent()
        .post(&url)
        .set("Content-Type", "application/json")
        .set("x-api-key", key)
        .set("anthropic-version", "2023-06-01")
        .send_json(body)
        .map_err(http_err)?
        .into_json()
        .map_err(|e| e.to_string())?;
    v["content"][0]["text"]
        .as_str()
        .map(str::to_string)
        .ok_or_else(|| format!("Resposta inesperada: {v}"))
}
