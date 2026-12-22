// Gera a coleção e o ambiente Postman do estoque-backend.
const fs = require('fs');
const path = require('path');

const outDir = process.argv[2];
fs.mkdirSync(outDir, { recursive: true });

const saveId = (varName, expr = 'json.id') => [
  'if (pm.response.code === 200 || pm.response.code === 201) {',
  '    const json = pm.response.json();',
  `    pm.environment.set("${varName}", ${expr});`,
  '}',
];

function req(name, method, urlPath, opts = {}) {
  const [rawPath] = urlPath.split('?');
  const segments = rawPath.split('/').filter(Boolean);
  const query = (opts.query || []).map(([key, value, enabled = true, description]) => {
    const q = { key, value };
    if (!enabled) q.disabled = true;
    if (description) q.description = description;
    return q;
  });
  const qs = query.filter(q => !q.disabled).map(q => `${q.key}=${q.value}`).join('&');
  const item = {
    name,
    request: {
      method,
      header: [],
      url: {
        raw: `{{baseUrl}}/${segments.join('/')}${qs ? '?' + qs : ''}`,
        host: ['{{baseUrl}}'],
        path: segments,
        ...(query.length ? { query } : {}),
      },
      ...(opts.description ? { description: opts.description } : {}),
    },
  };
  if (opts.body !== undefined) {
    item.request.header.push({ key: 'Content-Type', value: 'application/json' });
    item.request.body = {
      mode: 'raw',
      raw: JSON.stringify(opts.body, null, 2).replace(/"(\{\{\w+Id\}\})"/g, '$1'),
      options: { raw: { language: 'json' } },
    };
  }
  if (opts.noauth) item.request.auth = { type: 'noauth' };
  if (opts.test) {
    item.event = [{ listen: 'test', script: { type: 'text/javascript', exec: opts.test } }];
  }
  return item;
}

const folder = (name, description, item) => ({ name, description, item });
const page = (sort) => [
  ['page', '0', false, 'Página (começa em 0)'],
  ['size', '20', false, 'Itens por página'],
  ['sort', sort, false, 'Campo,direção'],
];
const periodo = [
  ['dataInicio', '{{dataInicio}}', true, 'AAAA-MM-DD'],
  ['dataFim', '{{dataFim}}', true, 'AAAA-MM-DD (inclusivo)'],
];

const categoriaBody = { nome: 'Bebidas', descricao: 'Refrigerantes, sucos e águas' };
const fornecedorBody = { nome: 'Distribuidora Exemplo Ltda', cnpj: '12345678000190', email: 'contato@exemplo.com', telefone: '(11) 99999-0000', nomeContato: 'Maria Souza' };
const produtoBody = {
  sku: 'REFRI-LATA-350', nome: 'Refrigerante lata 350ml', descricao: 'Lata 350ml', unidade: 'UN',
  precoCusto: 3.5, precoVenda: 7.0, estoqueMinimo: 10, estoqueIdeal: 48,
  categoriaId: '{{categoriaId}}', fornecedores: [{ fornecedorId: '{{fornecedorId}}', precoEmbalagem: 42.0, unidadesPorEmbalagem: 12 }], estoqueInicial: 24,
};


const items = [
  folder('Autenticação', 'Login público; demais rotas exigem o token JWT.', [
    req('Login', 'POST', 'api/auth/login', {
      noauth: true,
      body: { email: '{{email}}', senha: '{{senha}}' },
      description: 'Rota pública. Salva o token na variável de ambiente `token`, usada por toda a coleção.',
      test: [
        'pm.test("Status 200", () => pm.response.to.have.status(200));',
        'const json = pm.response.json();',
        'pm.environment.set("token", json.token);',
      ],
    }),
    req('Usuário logado (me)', 'GET', 'api/auth/me'),
    req('Alterar minha senha', 'PATCH', 'api/auth/senha', {
      body: { senhaAtual: '{{senha}}', novaSenha: 'novaSenha123' },
      description: 'Troca a senha do usuário logado (exige a senha atual). Nova senha: 8 a 72 caracteres. Retorna 204.',
    }),
  ]),
  folder('Categorias', 'Leitura: qualquer usuário logado. Escrita: ADMIN e GERENTE.', [
    req('Listar categorias', 'GET', 'api/categorias'),
    req('Buscar categoria', 'GET', 'api/categorias/{{categoriaId}}'),
    req('Criar categoria', 'POST', 'api/categorias', { body: categoriaBody, test: saveId('categoriaId') }),
    req('Atualizar categoria', 'PUT', 'api/categorias/{{categoriaId}}', { body: { ...categoriaBody, descricao: 'Bebidas em geral' } }),
    req('Excluir categoria', 'DELETE', 'api/categorias/{{categoriaId}}', { description: 'Retorna 204.' }),
  ]),
  folder('Fornecedores', 'Leitura: qualquer usuário logado. Escrita: ADMIN e GERENTE.', [
    req('Listar fornecedores', 'GET', 'api/fornecedores', {
      query: [['nome', '', false, 'Filtro por nome'], ...page('nome,asc')],
    }),
    req('Buscar fornecedor', 'GET', 'api/fornecedores/{{fornecedorId}}'),
    req('Criar fornecedor', 'POST', 'api/fornecedores', {
      body: fornecedorBody, test: saveId('fornecedorId'),
      description: 'CNPJ: 14 dígitos, só números (ou vazio).',
    }),
    req('Atualizar fornecedor', 'PUT', 'api/fornecedores/{{fornecedorId}}', { body: { ...fornecedorBody, telefone: '(11) 3333-0000' } }),
    req('Ativar fornecedor', 'PATCH', 'api/fornecedores/{{fornecedorId}}/ativar'),
    req('Inativar fornecedor', 'PATCH', 'api/fornecedores/{{fornecedorId}}/inativar'),
    req('Excluir fornecedor', 'DELETE', 'api/fornecedores/{{fornecedorId}}', {
      description: 'Exclui o fornecedor, ou apenas o inativa se houver produtos vinculados. Retorna 204.',
    }),
  ]),
  folder('Produtos', 'Leitura: qualquer usuário logado. Escrita: ADMIN e GERENTE.', [
    req('Listar produtos', 'GET', 'api/produtos', {
      query: [
        ['busca', '', false, 'Texto (nome/SKU)'],
        ['categoriaId', '{{categoriaId}}', false],
        ['fornecedorId', '{{fornecedorId}}', false],
        ['ativo', 'true', false],
        ['abaixoDoMinimo', 'true', false],
        ...page('nome,asc'),
      ],
    }),
    req('Produtos para reposição', 'GET', 'api/produtos/reposicao', {
      description: 'Produtos ativos no estoque mínimo ou abaixo, do mais crítico para o menos.',
    }),
    req('Buscar produto', 'GET', 'api/produtos/{{produtoId}}'),
    req('Criar produto', 'POST', 'api/produtos', {
      body: produtoBody, test: saveId('produtoId'),
      description: 'Unidades: UN, CX, PC, KG, LT, MT, PCT. `estoqueInicial` gera uma ENTRADA automática. `fornecedores` e `estoqueIdeal` são opcionais. Cada fornecedor tem o preço da embalagem e quantas unidades vêm nela.',
    }),
    req('Atualizar produto', 'PUT', 'api/produtos/{{produtoId}}', {
      body: { ...produtoBody, precoVenda: 7.5, estoqueInicial: undefined },
      description: 'O saldo só muda via movimentações.',
    }),
    req('Ativar produto', 'PATCH', 'api/produtos/{{produtoId}}/ativar'),
    req('Inativar produto', 'PATCH', 'api/produtos/{{produtoId}}/inativar'),
  ]),
  folder('Movimentações', 'Qualquer perfil (ADMIN, GERENTE e OPERADOR).', [
    req('Listar movimentações', 'GET', 'api/movimentacoes', {
      query: [
        ['produtoId', '{{produtoId}}', false],
        ['tipo', 'ENTRADA', false, 'ENTRADA, SAIDA ou AJUSTE'],
        ['dataInicio', '{{dataInicio}}', false, 'AAAA-MM-DD'],
        ['dataFim', '{{dataFim}}', false, 'AAAA-MM-DD'],
        ...page('dataMovimentacao,desc'),
      ],
    }),
    req('Movimentações agrupadas', 'GET', 'api/movimentacoes/agrupadas', {
      query: [
        ['produtoId', '{{produtoId}}', false],
        ['tipo', 'ENTRADA', false, 'ENTRADA, SAIDA ou AJUSTE'],
        ['dataInicio', '{{dataInicio}}', false, 'AAAA-MM-DD'],
        ['dataFim', '{{dataFim}}', false, 'AAAA-MM-DD'],
        ['page', '0', false],
        ['size', '20', false],
      ],
      description: 'Somadas por dia, produto e tipo, dos dias mais recentes para os mais antigos.',
    }),
    req('Buscar movimentação', 'GET', 'api/movimentacoes/{{movimentacaoId}}'),
    req('Registrar entrada', 'POST', 'api/movimentacoes', {
      body: { produtoId: '{{produtoId}}', tipo: 'ENTRADA', quantidade: 12, custoUnitario: 3.6, documento: 'NF 1234', observacao: 'Compra semanal' },
      test: saveId('movimentacaoId'),
      description: '`custoUnitario` (opcional, só em ENTRADA) atualiza o preço de custo do produto.',
    }),
    req('Registrar saída', 'POST', 'api/movimentacoes', {
      body: { produtoId: '{{produtoId}}', tipo: 'SAIDA', quantidade: 2, observacao: 'Avaria' },
      test: saveId('movimentacaoId'),
    }),
    req('Registrar ajuste (inventário)', 'POST', 'api/movimentacoes', {
      body: { produtoId: '{{produtoId}}', tipo: 'AJUSTE', quantidade: 30, observacao: 'Contagem de inventário' },
      test: saveId('movimentacaoId'),
      description: 'No AJUSTE, `quantidade` é o novo saldo contado.',
    }),
  ]),
  folder('Comandas', 'Qualquer perfil. Cancelar comanda já fechada (estorno): só ADMIN e GERENTE.', [
    req('Garçons ativos', 'GET', 'api/comandas/garcons', {
      test: saveId('garcomId', 'json[0].id'),
      description: 'Id e nome de quem pode atender. Salva o primeiro em `garcomId`, obrigatório para abrir comanda.',
    }),
    req('Comandas abertas', 'GET', 'api/comandas/abertas'),
    req('Histórico (fechadas e canceladas)', 'GET', 'api/comandas', {
      query: [
        ['status', 'FECHADA', false, 'FECHADA ou CANCELADA'],
        ['tipo', 'MESA', false, 'MESA ou BALCAO'],
        ['numero', '', false],
        ['dataInicio', '{{dataInicio}}', false, 'AAAA-MM-DD (data de encerramento)'],
        ['dataFim', '{{dataFim}}', false, 'AAAA-MM-DD'],
        ...page('encerradaEm,desc'),
      ],
    }),
    req('Buscar comanda', 'GET', 'api/comandas/{{comandaId}}'),
    req('Abrir comanda', 'POST', 'api/comandas', {
      body: { numero: 10, mesa: '5', cliente: 'João', garcomId: '{{garcomId}}', observacao: '' },
      test: saveId('comandaId'),
      description: '409 se já houver uma comanda aberta com o mesmo número.',
    }),
    req('Atualizar comanda', 'PUT', 'api/comandas/{{comandaId}}', {
      body: { numero: 10, mesa: '6', cliente: 'João', garcomId: '{{garcomId}}', observacao: 'Mudou de mesa' },
    }),
    req('Lançar item', 'POST', 'api/comandas/{{comandaId}}/itens', {
      body: { produtoId: '{{produtoId}}', quantidade: 2, observacao: 'Gelado' },
      test: saveId('itemId', 'json.itens[json.itens.length - 1].id'),
      description: 'Usa o preço de venda atual do produto. Salva o id do último item em `itemId`.',
    }),
    req('Alterar quantidade do item (+/−)', 'POST', 'api/comandas/{{comandaId}}/itens/{{itemId}}/quantidade', {
      body: { delta: 1 },
      description: 'Soma `delta` (positivo ou negativo) à quantidade; chegando a zero, o item é cancelado.',
    }),
    req('Cancelar item', 'DELETE', 'api/comandas/{{comandaId}}/itens/{{itemId}}'),
    req('Fechar comanda', 'POST', 'api/comandas/{{comandaId}}/fechar', {
      body: { taxaServico: true, desconto: 0, pessoas: 1, pagamentos: [{ forma: 'PIX', valor: 50.0 }] },
      description: 'Confere pagamentos e baixa o estoque. Formas: DINHEIRO, PIX, DEBITO, CREDITO. Ajuste o valor ao total da comanda (veja "Buscar comanda").',
    }),
    req('Cancelar comanda', 'POST', 'api/comandas/{{comandaId}}/cancelar', {
      body: { motivo: 'Cliente desistiu' },
      description: 'Aberta: sem cobrança e sem mexer no estoque. Fechada (só ADMIN e GERENTE): desfaz a venda e devolve os itens ao estoque.',
    }),
    req('Venda de balcão', 'POST', 'api/comandas/balcao', {
      body: { itens: [{ produtoId: '{{produtoId}}', quantidade: 1 }], cliente: 'Maria', desconto: 0, pagamentos: [{ forma: 'DINHEIRO', valor: 10.0 }] },
      test: saveId('comandaId'),
      description: 'Itens e pagamento de uma vez; já sai fechada e baixa o estoque.',
    }),
  ]),
  folder('Dashboard', 'Qualquer usuário logado.', [
    req('Resumo', 'GET', 'api/dashboard/resumo'),
  ]),
  folder('Relatórios', 'Só ADMIN e GERENTE. Períodos de até um ano, fim inclusivo.', [
    req('Vendas', 'GET', 'api/relatorios/vendas', { query: periodo }),
    req('Produtos vendidos', 'GET', 'api/relatorios/produtos-vendidos', { query: periodo }),
    req('Posição do estoque', 'GET', 'api/relatorios/estoque', {
      query: [['categoriaId', '{{categoriaId}}', false], ['somenteAbaixoDoMinimo', 'false', true]],
    }),
    req('Cancelamentos e ajustes', 'GET', 'api/relatorios/cancelamentos', { query: periodo }),
  ]),
  folder('Avisos de estoque', 'ADMIN e GERENTE, exceto "Confirmar pelo link" (pública).', [
    req('Minhas preferências', 'GET', 'api/avisos-estoque/preferencias'),
    req('Salvar preferências', 'PUT', 'api/avisos-estoque/preferencias', {
      body: { ativo: true, canais: ['EMAIL'], modo: 'INTERVALO', intervaloHoras: 4, horario: '08:00:00', whatsapp: null },
      description: 'Canais: EMAIL, SMS, WHATSAPP (WhatsApp exige `whatsapp`). Modo: INTERVALO (usa `intervaloHoras`, 1–24) ou DIARIO (usa `horario`).',
    }),
    req('Enviar teste', 'POST', 'api/avisos-estoque/preferencias/teste', {
      query: [['canal', 'EMAIL', true, 'EMAIL, SMS ou WHATSAPP']],
    }),
    req('Aviso pendente', 'GET', 'api/avisos-estoque/pendente'),
    req('Confirmar recebimento', 'POST', 'api/avisos-estoque/confirmar', { description: 'Retorna 204.' }),
    req('Confirmar pelo link (público)', 'POST', 'api/avisos-estoque/confirmar-link', {
      noauth: true,
      body: { token: 'COLE_AQUI_O_TOKEN_DO_LINK' },
      description: 'Rota pública: o token que vem no link da mensagem é a credencial.',
    }),
  ]),
  folder('Usuários', 'Somente ADMIN.', [
    req('Listar usuários', 'GET', 'api/usuarios'),
    req('Buscar usuário', 'GET', 'api/usuarios/{{usuarioId}}'),
    req('Criar usuário', 'POST', 'api/usuarios', {
      body: { nome: 'Operador Teste', email: 'operador@estoque.local', senha: 'senha12345', perfil: 'OPERADOR' },
      test: saveId('usuarioId'),
      description: 'Perfis: ADMIN, GERENTE, OPERADOR. Senha: 8 a 72 caracteres.',
    }),
    req('Atualizar usuário', 'PUT', 'api/usuarios/{{usuarioId}}', {
      body: { nome: 'Operador Teste', email: 'operador@estoque.local', perfil: 'GERENTE', ativo: true },
    }),
    req('Redefinir senha', 'PATCH', 'api/usuarios/{{usuarioId}}/senha', {
      body: { novaSenha: 'outraSenha123' }, description: 'Retorna 204.',
    }),
  ]),
];

const collection = {
  info: {
    name: 'Estoque Backend API',
    description: 'Endpoints de `br.com.estoque.controller`. Selecione o ambiente "Estoque - Local" e rode **Autenticação › Login** primeiro: o token é salvo e usado por toda a coleção. As requisições de criação salvam o id retornado (categoriaId, produtoId, comandaId...).',
    schema: 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json',
  },
  auth: { type: 'bearer', bearer: [{ key: 'token', value: '{{token}}', type: 'string' }] },
  item: items,
};

const hoje = new Date();
const iso = (d) => d.toISOString().slice(0, 10);
const inicioMes = new Date(hoje.getFullYear(), hoje.getMonth(), 1, 12);

const env = {
  name: 'Estoque - Local',
  values: [
    ['baseUrl', 'http://localhost:8080'],
    ['email', 'admin@estoque.local'],
    ['senha', 'admin123', 'secret'],
    ['token', '', 'secret'],
    ['categoriaId', '1'],
    ['fornecedorId', '1'],
    ['produtoId', '1'],
    ['movimentacaoId', '1'],
    ['comandaId', '1'],
    ['itemId', '1'],
    ['garcomId', '1'],
    ['usuarioId', '1'],
    ['dataInicio', iso(inicioMes)],
    ['dataFim', iso(hoje)],
  ].map(([key, value, type = 'default']) => ({ key, value, type, enabled: true })),
  _postman_variable_scope: 'environment',
};

fs.writeFileSync(path.join(outDir, 'estoque-backend.postman_collection.json'), JSON.stringify(collection, null, 2) + '\n');
fs.writeFileSync(path.join(outDir, 'estoque-local.postman_environment.json'), JSON.stringify(env, null, 2) + '\n');

let n = 0; items.forEach(f => n += f.item.length);
console.log(`ok: ${items.length} pastas, ${n} requisições`);
