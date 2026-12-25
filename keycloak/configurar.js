// Configura o Keycloak para o StockOnYou. Pode ser executado quantas vezes for preciso:
// cria o que falta e corrige o que estiver diferente. Não mexe nos usuários do realm.
//
//   node keycloak/configurar.js
//
// Credenciais de administrador: KEYCLOAK_ADMIN e KEYCLOAK_ADMIN_PASSWORD; sem elas, são lidas
// do contêiner (KEYCLOAK_CONTAINER). Se a conta usa autenticador no celular, informe também o código
// do momento em KEYCLOAK_ADMIN_CODIGO. A chave do cliente do backend fica em keycloak.properties,
// na raiz do projeto, fora do Git.
//
// As telas de login (keycloak/temas) são copiadas para o contêiner. Se ele for recriado, execute de novo.
//
// E-mail do "Esqueci minha senha": preencha email.properties, na raiz do projeto, também fora do
// Git (modelo em keycloak/email.exemplo.properties).
const { execFileSync } = require('child_process');
const fs = require('fs');
const path = require('path');

const env = process.env;
const URL_KC = (env.KEYCLOAK_URL || 'http://localhost:8091').replace(/\/$/, '');
const REALM = env.KEYCLOAK_REALM || 'estoque-realm';
const CONTEINER = env.KEYCLOAK_CONTAINER || 'keycloak-estoque';
const FRONTEND = (env.FRONTEND_URL || 'http://localhost:4200').replace(/\/$/, '');
const API = (env.API_URL || 'http://localhost:8080').replace(/\/$/, '');
const ARQUIVO_CHAVE = env.KEYCLOAK_ARQUIVO_CHAVE || path.join(__dirname, '..', 'keycloak.properties');

// Gerado por rede/instalar.ps1: endereço usado pelos outros aparelhos
const ARQUIVO_REDE = env.KEYCLOAK_ARQUIVO_REDE || path.join(__dirname, '..', 'rede.properties');
const ARQUIVO_EMAIL = env.KEYCLOAK_ARQUIVO_EMAIL || path.join(__dirname, '..', 'email.properties');

const CLIENTE_FRONTEND = 'estoque-app';
const CLIENTE_TESTES = 'estoque-testes';
const CLIENTE_BACKEND = 'estoque-backend';
const ESCOPO_API = 'estoque-api';
const TEMA = 'stockonyou';
const FLUXO_RECUPERAR = 'stockonyou recuperar senha';

let token;

async function chamar(metodo, caminho, corpo) {
  const resp = await fetch(`${URL_KC}/admin/realms/${REALM}${caminho}`, {
    method: metodo,
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    body: corpo === undefined ? undefined : JSON.stringify(corpo),
  });
  const texto = await resp.text();
  if (!resp.ok) throw new Error(`${metodo} ${caminho}: HTTP ${resp.status} ${texto}`);
  return texto ? JSON.parse(texto) : null;
}

function doConteiner(variavel) {
  return execFileSync('docker', ['exec', CONTEINER, 'printenv', variavel], { encoding: 'utf8' }).trim();
}

async function entrar() {
  const resp = await fetch(`${URL_KC}/realms/master/protocol/openid-connect/token`, {
    method: 'POST',
    body: new URLSearchParams({
      grant_type: 'password',
      client_id: 'admin-cli',
      username: env.KEYCLOAK_ADMIN || doConteiner('KEYCLOAK_ADMIN'),
      password: env.KEYCLOAK_ADMIN_PASSWORD || doConteiner('KEYCLOAK_ADMIN_PASSWORD'),
      ...(env.KEYCLOAK_ADMIN_CODIGO && { totp: env.KEYCLOAK_ADMIN_CODIGO }),
    }),
  });
  if (!resp.ok) throw new Error(`Login de administrador recusado (HTTP ${resp.status})`);
  token = (await resp.json()).access_token;
}

/** Copia as telas de login do StockOnYou para o contêiner. */
function instalarTema() {
  try {
    execFileSync('docker', ['cp', path.join(__dirname, 'temas', TEMA), `${CONTEINER}:/opt/keycloak/themes/`], { stdio: 'pipe' });
  } catch (e) {
    // Pasta montada como volume somente leitura: o tema já está lá
    try {
      execFileSync('docker', ['exec', CONTEINER, 'test', '-f', `/opt/keycloak/themes/${TEMA}/login/theme.properties`], { stdio: 'pipe' });
    } catch {
      throw e;
    }
  }
}

async function configurarRealm() {
  const existe = await fetch(`${URL_KC}/admin/realms/${REALM}`, { headers: { Authorization: `Bearer ${token}` } });
  if (existe.status === 404) {
    const resp = await fetch(`${URL_KC}/admin/realms`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ realm: REALM, enabled: true }),
    });
    if (!resp.ok) throw new Error(`Criação do realm: HTTP ${resp.status} ${await resp.text()}`);
    await entrar(); // o token anterior não vale para o realm novo
  }
  await chamar('PUT', '', {
    displayName: 'StockOnYou',
    loginTheme: TEMA,
    internationalizationEnabled: true,
    supportedLocales: ['pt-BR'],
    defaultLocale: 'pt-BR',
    // Quem cadastra usuários é o StockOnYou
    registrationAllowed: false,
    // O nome de usuário é o e-mail e o acompanha quando ele muda
    registrationEmailAsUsername: true,
    // 5 senhas erradas seguidas: bloqueio temporário, que cresce até 15 minutos
    bruteForceProtected: true,
    permanentLockout: false,
    failureFactor: 5,
    waitIncrementSeconds: 60,
    maxFailureWaitSeconds: 900,
    // Mesma regra que o sistema já usava
    passwordPolicy: 'length(8) and maxLength(72) and notUsername and notEmail',
    // Token curto, renovado pelo frontend. Sem uso por 8 h ou depois de 12 h, exige novo login
    accessTokenLifespan: 300,
    ssoSessionIdleTimeout: 8 * 3600,
    ssoSessionMaxLifespan: 12 * 3600,
    // Registro de acessos (entradas, saídas e tentativas recusadas) por 30 dias
    eventsEnabled: true,
    eventsExpiration: 30 * 24 * 3600,
  });

  // Nome e e-mail são alterados só pelo StockOnYou, para os dois cadastros não divergirem.
  // O sistema tem um único campo de nome, então o sobrenome deixa de ser obrigatório.
  const perfil = await chamar('GET', '/users/profile');
  for (const atributo of perfil.attributes) {
    if (['username', 'email', 'firstName', 'lastName'].includes(atributo.name)) {
      atributo.permissions.edit = ['admin'];
    }
    if (atributo.name === 'lastName') delete atributo.required;
  }
  await chamar('PUT', '/users/profile', perfil);

  // Página de troca de senha. Desligada, a senha provisória nunca é trocada, e o link do
  // "Esqueci minha senha" entra no sistema sem pedir a senha nova.
  const trocaSenha = await chamar('GET', '/authentication/required-actions/UPDATE_PASSWORD');
  await chamar('PUT', '/authentication/required-actions/UPDATE_PASSWORD', { ...trocaSenha, enabled: true });

  await configurarRecuperacao();

  // Verificação em duas etapas: opcional, cada usuário ativa e desativa a sua em /conta/verificacao
  for (const acao of ['CONFIGURE_TOTP', 'delete_credential']) {
    const atual = await chamar('GET', `/authentication/required-actions/${acao}`);
    await chamar('PUT', `/authentication/required-actions/${acao}`, { ...atual, enabled: true, defaultAction: false });
  }
}

/**
 * "Esqueci minha senha" de quem usa a verificação em duas etapas: pede o código do celular. O fluxo original
 * deixa cadastrar outro celular só com o link do e-mail, o que anularia a verificação.
 */
async function configurarRecuperacao() {
  const fluxo = `/authentication/flows/${encodeURIComponent(FLUXO_RECUPERAR)}`;
  if (!(await chamar('GET', '/authentication/flows')).some((f) => f.alias === FLUXO_RECUPERAR)) {
    await chamar('POST', '/authentication/flows/reset%20credentials/copy', { newName: FLUXO_RECUPERAR });
  }
  const etapas = () => chamar('GET', `${fluxo}/executions`);
  const daEtapa = (lista, provedor) => lista.find((e) => e.providerId === provedor);
  let lista = await etapas();
  if (!daEtapa(lista, 'auth-otp-form')) {
    // O código entra no mesmo grupo da condição "usuário tem a verificação ativada"
    const condicao = lista.indexOf(daEtapa(lista, 'conditional-user-configured'));
    const grupo = lista.slice(0, condicao).reverse().find((e) => e.authenticationFlow);
    await chamar('POST', `/authentication/flows/${encodeURIComponent(grupo.displayName)}/executions/execution`, {
      provider: 'auth-otp-form',
    });
    lista = await etapas();
  }
  const codigo = daEtapa(lista, 'auth-otp-form');
  if (codigo.requirement !== 'REQUIRED') {
    await chamar('PUT', `${fluxo}/executions`, { ...codigo, requirement: 'REQUIRED' });
  }
  const trocarCelular = daEtapa(lista, 'reset-otp');
  if (trocarCelular) await chamar('DELETE', `/authentication/executions/${trocarCelular.id}`);
  await chamar('PUT', '', { resetCredentialsFlow: FLUXO_RECUPERAR });
}

/** Escopo que põe a API como destinatária (aud) do token; a API recusa token sem isso. */
async function configurarEscopo() {
  const buscar = async () => (await chamar('GET', '/client-scopes')).find((e) => e.name === ESCOPO_API);
  let escopo = await buscar();
  if (!escopo) {
    await chamar('POST', '/client-scopes', {
      name: ESCOPO_API,
      description: 'Acesso à API do StockOnYou',
      protocol: 'openid-connect',
      attributes: { 'include.in.token.scope': 'false', 'display.on.consent.screen': 'false' },
    });
    escopo = await buscar();
  }
  const mapeadores = await chamar('GET', `/client-scopes/${escopo.id}/protocol-mappers/models`);
  if (!mapeadores.some((m) => m.name === 'destinatario-api')) {
    await chamar('POST', `/client-scopes/${escopo.id}/protocol-mappers/models`, {
      name: 'destinatario-api',
      protocol: 'openid-connect',
      protocolMapper: 'oidc-audience-mapper',
      config: {
        'included.custom.audience': ESCOPO_API,
        'access.token.claim': 'true',
        'id.token.claim': 'false',
        'introspection.token.claim': 'true',
      },
    });
  }
  return escopo.id;
}

async function salvarCliente(clientId, dados) {
  const buscar = async () => (await chamar('GET', `/clients?clientId=${clientId}`))[0];
  let atual = await buscar();
  if (!atual) {
    await chamar('POST', '/clients', { clientId, protocol: 'openid-connect', ...dados });
    atual = await buscar();
  } else {
    await chamar('PUT', `/clients/${atual.id}`, {
      ...atual,
      ...dados,
      attributes: { ...atual.attributes, ...dados.attributes },
    });
  }
  return atual.id;
}

/** Cliente público (sem chave): só Authorization Code com PKCE. */
const clientePublico = (dados) => ({
  enabled: true,
  publicClient: true,
  standardFlowEnabled: true,
  implicitFlowEnabled: false,
  directAccessGrantsEnabled: false,
  serviceAccountsEnabled: false,
  fullScopeAllowed: false,
  ...dados,
  attributes: { 'pkce.code.challenge.method': 'S256', ...dados.attributes },
});

/** Endereços da tela: o deste computador e, se houver, o da rede. */
function enderecosDaTela() {
  const rede = fs.existsSync(ARQUIVO_REDE) && /^app\.url-frontend=(\S+)/m.exec(fs.readFileSync(ARQUIVO_REDE, 'utf8'));
  return [...new Set([FRONTEND, ...(rede ? [rede[1]] : [])])];
}

async function configurarClientes(escopoId) {
  const telas = enderecosDaTela();
  const frontend = await salvarCliente(CLIENTE_FRONTEND, clientePublico({
    name: 'StockOnYou',
    rootUrl: FRONTEND,
    baseUrl: FRONTEND,
    adminUrl: '',
    redirectUris: telas.map((t) => `${t}/*`),
    webOrigins: telas,
    attributes: { 'post.logout.redirect.uris': telas.map((t) => `${t}/*`).join('##') },
  }));
  const testes = await salvarCliente(CLIENTE_TESTES, clientePublico({
    name: 'StockOnYou (Swagger, Bruno e Postman)',
    redirectUris: [
      `${API}/swagger-ui/oauth2-redirect.html`,
      'https://oauth.usebruno.com/vscode/callback',
      'https://oauth.pstmn.io/v1/callback',
    ],
    webOrigins: [API],
  }));
  for (const id of [frontend, testes]) {
    await chamar('PUT', `/clients/${id}/default-client-scopes/${escopoId}`);
  }

  // Cliente do backend: não faz login de pessoas, só administra os usuários deste realm
  const backend = await salvarCliente(CLIENTE_BACKEND, {
    name: 'StockOnYou (cadastro de usuários)',
    enabled: true,
    publicClient: false,
    clientAuthenticatorType: 'client-secret',
    standardFlowEnabled: false,
    implicitFlowEnabled: false,
    directAccessGrantsEnabled: false,
    serviceAccountsEnabled: true,
    redirectUris: [],
    webOrigins: [],
  });
  const conta = await chamar('GET', `/clients/${backend}/service-account-user`);
  const [gestao] = await chamar('GET', '/clients?clientId=realm-management');
  const papeis = (await chamar('GET', `/clients/${gestao.id}/roles`)).filter((p) => p.name === 'manage-users');
  await chamar('POST', `/users/${conta.id}/role-mappings/clients/${gestao.id}`, papeis);

  const { value: chave } = await chamar('GET', `/clients/${backend}/client-secret`);
  fs.writeFileSync(
    ARQUIVO_CHAVE,
    `# Gerado por keycloak/configurar.js. Não versionar.\napp.keycloak.client-secret=${chave}\n`,
    { mode: 0o600 },
  );
}

/** Lê email.properties (CHAVE=valor); variáveis de ambiente têm prioridade. */
function lerEmail() {
  const arquivo = {};
  if (fs.existsSync(ARQUIVO_EMAIL)) {
    for (const linha of fs.readFileSync(ARQUIVO_EMAIL, 'utf8').split(/\r?\n/)) {
      const m = linha.match(/^\s*(MAIL_\w+)\s*=\s*(.*?)\s*$/);
      if (m) arquivo[m[1]] = m[2];
    }
  }
  const valor = (nome, padrao = '') => env[nome] || arquivo[nome] || padrao;
  const email = {
    host: valor('MAIL_HOST'),
    port: valor('MAIL_PORT', '587'),
    usuario: valor('MAIL_USERNAME'),
    senha: valor('MAIL_PASSWORD'),
    starttls: valor('MAIL_STARTTLS', 'true'),
  };
  email.remetente = valor('MAIL_FROM', email.usuario);
  // O Google mostra a senha de app em grupos de 4 letras; os espaços não fazem parte dela
  if (email.host === 'smtp.gmail.com') email.senha = email.senha.replace(/\s/g, '');
  return email;
}

/** Envio de e-mail (necessário para "Esqueci minha senha"). Sem os dados, não altera nada. */
async function configurarEmail() {
  const email = lerEmail();
  if (!email.host || !email.remetente || (email.usuario && !email.senha)) return false;
  await chamar('PUT', '', {
    resetPasswordAllowed: true,
    // Validade do link enviado por e-mail
    actionTokenGeneratedByUserLifespan: 15 * 60,
    smtpServer: {
      host: email.host,
      port: email.port,
      from: email.remetente,
      fromDisplayName: 'StockOnYou',
      starttls: email.starttls,
      auth: String(Boolean(email.usuario)),
      user: email.usuario,
      password: email.senha,
    },
  });
  return true;
}

(async () => {
  await entrar();
  instalarTema();
  await configurarRealm();
  await configurarClientes(await configurarEscopo());
  const email = await configurarEmail();
  console.log(`Realm ${REALM} configurado em ${URL_KC}.`);
  console.log(`Chave do backend gravada em ${ARQUIVO_CHAVE}.`);
  console.log(email
    ? 'E-mail configurado: "Esqueci minha senha" ligado.'
    : 'E-mail não alterado: preencha email.properties (modelo em keycloak/email.exemplo.properties).');
})().catch((e) => {
  console.error(e.message);
  process.exit(1);
});
