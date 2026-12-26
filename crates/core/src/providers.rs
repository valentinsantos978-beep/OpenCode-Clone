//! Catálogo de provedores de IA.
//!
//! Quase todos expõem a API no formato OpenAI (`POST {base}/chat/completions`),
//! então um único cliente cobre a maioria. Anthropic usa formato próprio.
//! Edite `base_url` / `default_model` aqui se algum endpoint mudar.

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Kind {
    /// Resposta local de teste, sem rede.
    Demo,
    /// Formato OpenAI `/chat/completions`.
    OpenAi,
    /// Formato Anthropic `/messages`.
    Anthropic,
}

#[derive(Clone, Copy, Debug)]
pub struct Provider {
    pub id: &'static str,
    pub name: &'static str,
    pub category: &'static str,
    pub base_url: &'static str,
    pub default_model: &'static str,
    pub kind: Kind,
    pub key_required: bool,
}

const fn cloud(
    id: &'static str,
    name: &'static str,
    category: &'static str,
    base_url: &'static str,
    default_model: &'static str,
) -> Provider {
    Provider { id, name, category, base_url, default_model, kind: Kind::OpenAi, key_required: true }
}

const fn anthropic(
    id: &'static str,
    name: &'static str,
    base_url: &'static str,
    default_model: &'static str,
) -> Provider {
    Provider {
        id,
        name,
        category: "Geral",
        base_url,
        default_model,
        kind: Kind::Anthropic,
        key_required: true,
    }
}

const fn local(
    id: &'static str,
    name: &'static str,
    base_url: &'static str,
    default_model: &'static str,
) -> Provider {
    Provider { id, name, category: "Local", base_url, default_model, kind: Kind::OpenAi, key_required: false }
}

pub const ALL: &[Provider] = &[
    Provider {
        id: "demo",
        name: "Modo demo (offline)",
        category: "Offline",
        base_url: "",
        default_model: "demo",
        kind: Kind::Demo,
        key_required: false,
    },
    // ---- Geral / grandes laboratórios ----
    anthropic("anthropic", "Anthropic (Claude)", "https://api.anthropic.com/v1", "claude-3-5-haiku-latest"),
    cloud("openai", "OpenAI", "Geral", "https://api.openai.com/v1", "gpt-4o-mini"),
    cloud("gemini", "Google Gemini", "Geral", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-1.5-flash"),
    cloud("mistral", "Mistral AI", "Europa", "https://api.mistral.ai/v1", "mistral-small-latest"),
    cloud("codestral", "Mistral Codestral", "Europa", "https://codestral.mistral.ai/v1", "codestral-latest"),
    cloud("xai", "xAI (Grok)", "Geral", "https://api.x.ai/v1", "grok-2-latest"),
    cloud("cohere", "Cohere", "Geral", "https://api.cohere.ai/compatibility/v1", "command-r"),
    cloud("ai21", "AI21 Labs", "Geral", "https://api.ai21.com/studio/v1", "jamba-mini"),
    cloud("writer", "Writer", "Geral", "https://api.writer.com/v1", "palmyra-x5"),
    cloud("reka", "Reka", "Geral", "https://api.reka.ai/v1", "reka-flash"),
    cloud("inflection", "Inflection", "Geral", "https://api.inflection.ai/external/api/v1", "inflection_3_pi"),
    cloud("nvidia", "NVIDIA NIM", "Geral", "https://integrate.api.nvidia.com/v1", "meta/llama-3.1-8b-instruct"),
    cloud("github", "GitHub Models", "Geral", "https://models.inference.ai.azure.com", "gpt-4o-mini"),
    cloud("huggingface", "Hugging Face", "Open-source", "https://router.huggingface.co/v1", "meta-llama/Llama-3.1-8B-Instruct"),
    // ---- Ultra-rápido / inferência ----
    cloud("groq", "Groq", "Ultra-rápido", "https://api.groq.com/openai/v1", "llama-3.1-8b-instant"),
    cloud("cerebras", "Cerebras", "Ultra-rápido", "https://api.cerebras.ai/v1", "llama3.1-8b"),
    cloud("sambanova", "SambaNova", "Ultra-rápido", "https://api.sambanova.ai/v1", "Meta-Llama-3.1-8B-Instruct"),
    cloud("fireworks", "Fireworks AI", "Ultra-rápido", "https://api.fireworks.ai/inference/v1", "accounts/fireworks/models/llama-v3p1-8b-instruct"),
    cloud("together", "Together AI", "Open-source", "https://api.together.xyz/v1", "meta-llama/Llama-3-8b-chat-hf"),
    cloud("deepinfra", "DeepInfra", "Open-source", "https://api.deepinfra.com/v1/openai", "meta-llama/Meta-Llama-3.1-8B-Instruct"),
    cloud("hyperbolic", "Hyperbolic", "Open-source", "https://api.hyperbolic.xyz/v1", "meta-llama/Meta-Llama-3.1-8B-Instruct"),
    cloud("novita", "Novita AI", "Open-source", "https://api.novita.ai/v3/openai", "meta-llama/llama-3.1-8b-instruct"),
    cloud("nebius", "Nebius AI Studio", "Nuvem", "https://api.studio.nebius.ai/v1", "meta-llama/Meta-Llama-3.1-8B-Instruct"),
    cloud("anyscale", "Anyscale", "Nuvem", "https://api.endpoints.anyscale.com/v1", "meta-llama/Meta-Llama-3-8B-Instruct"),
    cloud("friendli", "Friendli AI", "Nuvem", "https://api.friendli.ai/serverless/v1", "meta-llama-3.1-8b-instruct"),
    cloud("lambda", "Lambda Inference", "Nuvem", "https://api.lambda.ai/v1", "llama3.1-8b-instruct"),
    cloud("baseten", "Baseten", "Nuvem", "https://inference.baseten.co/v1", "meta-llama/Llama-3.1-8B-Instruct"),
    cloud("octoai", "OctoAI", "Nuvem", "https://text.octoai.run/v1", "meta-llama-3.1-8b-instruct"),
    cloud("lepton", "Lepton AI", "Nuvem", "https://api.lepton.ai/api/v1", "llama3.1-8b"),
    cloud("crusoe", "Crusoe", "Nuvem", "https://managed-inference-api-proxy.crusoecloud.com/v1", "meta-llama/Meta-Llama-3.1-8B-Instruct"),
    cloud("parasail", "Parasail", "Nuvem", "https://api.parasail.io/v1", "parasail-llama-3-8b"),
    cloud("ppinfra", "PPIO", "Ásia", "https://api.ppinfra.com/openai/v1", "meta-llama/llama-3.1-8b-instruct"),
    cloud("nscale", "Nscale", "Europa", "https://inference.api.nscale.com/v1", "meta-llama/Llama-3.1-8B-Instruct"),
    cloud("monsterapi", "Monster API", "Nuvem", "https://llm.monsterapi.ai/v1", "meta-llama/Meta-Llama-3.1-8B-Instruct"),
    cloud("targon", "Targon", "Nuvem", "https://api.targon.com/v1", "meta-llama/Llama-3.1-8B-Instruct"),
    cloud("akash", "Akash ML", "Nuvem", "https://api.akashml.com/v1", "Meta-Llama-3-1-8B-Instruct-FP8"),
    cloud("kluster", "Kluster AI", "Nuvem", "https://api.kluster.ai/v1", "klusterai/Meta-Llama-3.3-70B-Instruct-Turbo"),
    cloud("inferencenet", "Inference.net", "Nuvem", "https://api.inference.net/v1", "meta-llama/llama-3.2-11b-vision-instruct"),
    cloud("featherless", "Featherless AI", "Open-source", "https://api.featherless.ai/v1", "meta-llama/Meta-Llama-3.1-8B-Instruct"),
    cloud("venice", "Venice AI", "Open-source", "https://api.venice.ai/api/v1", "llama-3.3-70b"),
    cloud("glhf", "GLHF", "Open-source", "https://glhf.chat/api/openai/v1", "hf:meta-llama/Llama-3.1-8B-Instruct"),
    cloud("chutes", "Chutes", "Open-source", "https://llm.chutes.ai/v1", "deepseek-ai/DeepSeek-V3"),
    cloud("nous", "Nous Research", "Open-source", "https://inference-api.nousresearch.com/v1", "Hermes-3-Llama-3.1-70B"),
    cloud("morph", "Morph", "Open-source", "https://api.morphllm.com/v1", "morph-v3-fast"),
    cloud("inception", "Inception Labs", "Geral", "https://api.inceptionlabs.ai/v1", "mercury-coder-small"),
    cloud("upstage", "Upstage (Solar)", "Ásia", "https://api.upstage.ai/v1/solar", "solar-mini"),
    cloud("sakura", "Sakura Internet", "Ásia", "https://api.ai.sakura.ad.jp/v1", "gpt-oss-120b"),
    cloud("perplexity", "Perplexity (busca + IA)", "Geral", "https://api.perplexity.ai", "sonar"),
    cloud("meta_llama", "Meta Llama API", "Geral", "https://api.llama.com/compat/v1", "Llama-4-Scout-17B-16E-Instruct-FP8"),
    // ---- Gateways / roteadores ----
    cloud("openrouter", "OpenRouter (300+ modelos)", "Gateway", "https://openrouter.ai/api/v1", "openrouter/auto"),
    cloud("requesty", "Requesty", "Gateway", "https://router.requesty.ai/v1", "openai/gpt-4o-mini"),
    cloud("helicone", "Helicone", "Gateway", "https://ai-gateway.helicone.ai/v1", "gpt-4o-mini"),
    cloud("portkey", "Portkey", "Gateway", "https://api.portkey.ai/v1", "gpt-4o-mini"),
    cloud("vercel", "Vercel AI Gateway", "Gateway", "https://ai-gateway.vercel.sh/v1", "openai/gpt-4o-mini"),
    cloud("poe", "Poe", "Gateway", "https://api.poe.com/v1", "Claude-3.5-Haiku"),
    cloud("glama", "Glama", "Gateway", "https://glama.ai/api/gateway/openai/v1", "openai/gpt-4o-mini"),
    cloud("unify", "Unify", "Gateway", "https://api.unify.ai/v0", "llama-3.1-8b-chat@together-ai"),
    cloud("aimlapi", "AIMLAPI (400+ modelos)", "Gateway", "https://api.aimlapi.com/v1", "gpt-4o-mini"),
    cloud("abacus", "Abacus.AI RouteLLM", "Gateway", "https://routellm.abacus.ai/v1", "route-llm"),
    cloud("martian", "Martian", "Gateway", "https://withmartian.com/api/openai/v1", "gpt-4o-mini"),
    cloud("jina", "Jina AI", "Gateway", "https://deepsearch.jina.ai/v1", "jina-deepsearch-v1"),
    cloud("clarifai", "Clarifai", "Gateway", "https://api.clarifai.com/v2/ext/openai/v1", "openai/chat-completion/models/gpt-4o-mini"),
    cloud("openpipe", "OpenPipe", "Gateway", "https://api.openpipe.ai/api/v1", "openpipe:your-model"),
    // ---- China ----
    cloud("deepseek", "DeepSeek", "China", "https://api.deepseek.com/v1", "deepseek-chat"),
    cloud("moonshot", "Moonshot (Kimi)", "China", "https://api.moonshot.cn/v1", "moonshot-v1-8k"),
    cloud("zhipu", "Zhipu GLM", "China", "https://open.bigmodel.cn/api/paas/v4", "glm-4-flash"),
    cloud("zhipu_intl", "Z.AI (GLM internacional)", "China", "https://api.z.ai/api/paas/v4", "glm-4.5-flash"),
    cloud("qwen", "Alibaba Qwen (DashScope intl)", "China", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
    cloud("qwen_cn", "Alibaba Qwen (DashScope China)", "China", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
    cloud("moonshot_intl", "Moonshot Kimi (internacional)", "China", "https://api.moonshot.ai/v1", "moonshot-v1-8k"),
    cloud("baichuan", "Baichuan", "China", "https://api.baichuan-ai.com/v1", "Baichuan4"),
    cloud("yi", "01.AI (Yi)", "China", "https://api.lingyiwanwu.com/v1", "yi-large"),
    cloud("minimax", "MiniMax", "China", "https://api.minimax.chat/v1", "abab6.5s-chat"),
    cloud("stepfun", "StepFun", "China", "https://api.stepfun.com/v1", "step-1-8k"),
    cloud("doubao", "ByteDance Doubao (Ark)", "China", "https://ark.cn-beijing.volces.com/api/v3", "doubao-lite-4k"),
    cloud("hunyuan", "Tencent Hunyuan", "China", "https://api.hunyuan.cloud.tencent.com/v1", "hunyuan-lite"),
    cloud("qianfan", "Baidu Qianfan (ERNIE)", "China", "https://qianfan.baidubce.com/v2", "ernie-speed-8k"),
    cloud("spark", "iFlytek Spark", "China", "https://spark-api-open.xf-yun.com/v1", "generalv3.5"),
    cloud("sensenova", "SenseNova", "China", "https://api.sensenova.cn/compatible-mode/v1", "SenseChat-5"),
    cloud("siliconflow", "SiliconFlow", "China", "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-7B-Instruct"),
    cloud("modelscope", "ModelScope", "China", "https://api-inference.modelscope.cn/v1", "Qwen/Qwen2.5-Coder-32B-Instruct"),
    cloud("gitee", "Gitee AI", "China", "https://ai.gitee.com/v1", "Qwen2.5-72B-Instruct"),
    cloud("infini", "Infini AI", "China", "https://cloud.infini-ai.com/maas/v1", "qwen2.5-72b-instruct"),
    cloud("qiniu", "Qiniu AI", "China", "https://api.qnaigc.com/v1", "deepseek-v3"),
    // ---- Brasil ----
    cloud("maritaca", "Maritaca AI (Sabiá)", "Brasil", "https://chat.maritaca.ai/api", "sabia-3"),
    // ---- Europa / Índia / outros ----
    cloud("scaleway", "Scaleway Generative APIs", "Europa", "https://api.scaleway.ai/v1", "meta-llama-3.1-8b-instruct"),
    cloud("ovhcloud", "OVHcloud AI Endpoints", "Europa", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1", "Meta-Llama-3_1-8B-Instruct"),
    cloud("ionos", "IONOS AI Model Hub", "Europa", "https://openai.inference.de-txl.ionos.com/v1", "meta-llama/Meta-Llama-3.1-8B-Instruct"),
    cloud("sarvam", "Sarvam AI", "Ásia", "https://api.sarvam.ai/v1", "sarvam-m"),
    cloud("krutrim", "Krutrim", "Ásia", "https://cloud.olakrutrim.com/v1", "Llama-3.3-70B-Instruct"),
    // ---- Locais / self-hosted (chave opcional; no celular use o IP do PC) ----
    local("ollama", "Ollama (local)", "http://localhost:11434/v1", "llama3.2"),
    local("lmstudio", "LM Studio (local)", "http://localhost:1234/v1", "local-model"),
    local("vllm", "vLLM (servidor próprio)", "http://localhost:8000/v1", "meta-llama/Llama-3.1-8B-Instruct"),
    local("localai", "LocalAI", "http://localhost:8080/v1", "gpt-4"),
    local("llamacpp", "llama.cpp server", "http://localhost:8080/v1", "default"),
    local("llamafile", "llamafile", "http://localhost:8080/v1", "LLaMA_CPP"),
    local("textgen", "Text Generation WebUI", "http://localhost:5000/v1", "local-model"),
    local("tabby", "TabbyAPI", "http://localhost:5000/v1", "local-model"),
    local("koboldcpp", "KoboldCpp", "http://localhost:5001/v1", "koboldcpp"),
    local("jan", "Jan", "http://localhost:1337/v1", "jan-nano"),
    local("sglang", "SGLang", "http://localhost:30000/v1", "default"),
    local("xinference", "Xinference", "http://localhost:9997/v1", "llama-3"),
    local("litellm", "LiteLLM Proxy", "http://localhost:4000/v1", "gpt-4o-mini"),
    local("openwebui", "Open WebUI", "http://localhost:3000/api", "llama3.2"),
    // ---- Personalizado ----
    Provider {
        id: "custom",
        name: "Personalizado (OpenAI-compatível)",
        category: "Personalizado",
        base_url: "https://api.exemplo.com/v1",
        default_model: "modelo",
        kind: Kind::OpenAi,
        key_required: false,
    },
];

/// Busca um provedor pelo id.
pub fn find(id: &str) -> Option<&'static Provider> {
    ALL.iter().find(|p| p.id == id)
}
