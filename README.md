# Oficinas API

API backend em Kotlin + Gradle para o sistema das 3 oficinas de moto. O projeto concentra consultas de estoque, movimentações, autenticação por perfis e administração de backups em uma API HTTP construída com Ktor.

## Estado atual

O projeto está na branch `develop`, com as seguintes fases implementadas:

- API inicial de estoque.
- Testes unitários do domínio e da API.
- Persistência SQLite.
- Estoque independente nas três oficinas.
- Entrada, saída e ajuste de estoque.
- Bloqueio de movimentação para `SERVICO`.
- Proteção contra saldo negativo.
- Movimentações concorrentes protegidas por transação `BEGIN IMMEDIATE`.
- CORS para aplicações locais.
- Autenticação JWT com perfis `SELLER`, `MECHANIC` e `OWNER`.
- Senhas armazenadas com BCrypt.
- Backup, listagem e restauração do banco SQLite.
- Validação de integridade dos backups.
- Auditoria do usuário responsável em cada movimentação de estoque.
- Logs estruturados das requisições HTTP.
- Métricas básicas de requisições, respostas e movimentações.
- Exportação compatível com Prometheus em `/metrics`.
- Cadastro rápido de clientes com nome, email opcional e dois contatos telefônicos.

Última fase concluída: observabilidade operacional com logs e métricas.

## Arquitetura

O projeto segue arquitetura em camadas:

```text
src/
  model/       Entidades, enums e DTOs de entrada e saída
  repository/  Contratos e implementações de acesso a dados
  service/     Regras de negócio e autenticação
  routes/      Rotas REST e tratamento HTTP
  test/        Testes unitários, integração SQLite e endpoints HTTP
```

Dependências principais:

- Kotlin 1.9.24
- Gradle
- Ktor 2.3.13
- SQLite JDBC
- JUnit 5
- Auth0 JWT
- BCrypt

## Requisitos

- Java/JDK 21
- Windows PowerShell
- Gradle Wrapper incluído no projeto

## Configuração

As variáveis podem ser definidas no terminal PowerShell:

```powershell
$env:PORT = "8080"
$env:DATABASE_PATH = "oficinas.db"
$env:BACKUP_DIRECTORY = "backups"
$env:JWT_SECRET = "troque-este-segredo"
$env:ADMIN_USERNAME = "owner"
$env:ADMIN_PASSWORD = "change-me"
$env:CORS_ALLOWED_HOSTS = "localhost,127.0.0.1"
$env:METRICS_TOKEN = "troque-tambem-este-token"
```

Variáveis:

| Variável | Padrão | Uso |
|---|---|---|
| `PORT` | `8080` | Porta HTTP |
| `DATABASE_PATH` | `oficinas.db` | Arquivo SQLite |
| `BACKUP_DIRECTORY` | `backups` | Diretório dos backups |
| `JWT_SECRET` | segredo de desenvolvimento | Assinatura dos tokens JWT |
| `ADMIN_USERNAME` | `owner` | Usuário proprietário criado na inicialização |
| `ADMIN_PASSWORD` | `change-me` | Senha do proprietário |
| `CORS_ALLOWED_HOSTS` | localhost e 127.0.0.1 | Origem permitida pelo CORS |
| `METRICS_TOKEN` | vazio | Proteção opcional do endpoint `/metrics` por Bearer token |

Em ambiente real, altere obrigatoriamente `JWT_SECRET` e `ADMIN_PASSWORD`.

## Executando

Inicie a API:

```powershell
./gradlew.bat run
```

A API ficará disponível em:

```text
http://localhost:8080
```

Verifique o estado:

```powershell
Invoke-RestMethod http://localhost:8080/health
```

## Autenticação

Faça login:

```powershell
$body = @{ username = "owner"; password = "change-me" } | ConvertTo-Json

$login = Invoke-RestMethod `
  -Uri "http://localhost:8080/auth/login" `
  -Method Post `
  -ContentType "application/json" `
  -Body $body

$headers = @{ Authorization = "Bearer $($login.accessToken)" }
```

Perfis disponíveis:

- `SELLER`: vendedor.
- `MECHANIC`: mecânico.
- `OWNER`: proprietário com acesso administrativo.

Sem token, as rotas protegidas retornam `401`. Perfis sem permissão retornam `403`.

## Principais endpoints

### Saúde

- `GET /health`

### Autenticação

- `POST /auth/login`

### Oficinas

- `GET /workshops`
- `GET /workshops/{workshopId}`

### Catálogo

- `GET /catalog-items`
- `GET /catalog-items/{catalogItemId}`
- `POST /catalog-items` — proprietário

Filtros disponíveis:

- `query`
- `brand`
- `minPrice`
- `maxPrice`

### Clientes

- `GET /customers`
- `GET /customers?query={nome, email ou contato}`
- `GET /customers/{customerId}`
- `POST /customers`

Campos de criação:

- `name`: nome do cliente, obrigatório.
- `email`: email do cliente, opcional e validado quando informado.
- `contact1`: telefone ou celular principal, obrigatório.
- `contact2`: telefone ou celular secundário, opcional.

As rotas de clientes exigem JWT e permitem perfis `SELLER`, `MECHANIC` e `OWNER`.

Exemplo:

```powershell
$customer = @{ name = "João Silva"; email = "joao.silva@example.com"; contact1 = "62999990001"; contact2 = "62988880002" } | ConvertTo-Json

Invoke-RestMethod `
  -Uri "http://localhost:8080/customers" `
  -Method Post `
  -Headers $headers `
  -ContentType "application/json" `
  -Body $customer
```

### Estoque

- `GET /stock/{catalogItemId}?currentWorkshopId={workshopId}`
- `GET /stock/workshops/{workshopId}/items/{catalogItemId}`

### Movimentações

- `GET /stock-movements`
- `GET /stock-movements?workshopId={workshopId}`
- `GET /stock-movements?catalogItemId={catalogItemId}`
- `POST /stock-movements` — vendedor, mecânico ou proprietário

Tipos de movimentação:

- `IN`: entrada.
- `OUT`: saída.
- `ADJUSTMENT`: ajuste positivo ou negativo.

Cada movimentação registrada inclui `actorUsername`, identificando o usuário autenticado responsável pela operação. Movimentações feitas por processos internos podem registrar o valor como nulo.

### Métricas administrativas

- `GET /admin/metrics` — proprietário
- `GET /metrics` — scraping Prometheus; protegido por `METRICS_TOKEN` quando configurado

A resposta inclui uptime, total de requisições, respostas de sucesso, erros 4xx, erros 5xx e movimentações por tipo (`IN`, `OUT`, `ADJUSTMENT`).

### Backups

- `GET /admin/backups` — proprietário
- `POST /admin/backups` — proprietário
- `POST /admin/backups/{backupName}/restore` — proprietário

Exemplo protegido:

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8080/workshops" `
  -Headers $headers
```

Crie um backup:

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8080/admin/backups" `
  -Method Post `
  -Headers $headers
```

Liste os backups:

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8080/admin/backups" `
  -Headers $headers
```

## Testes

Execute toda a suíte:

```powershell
./gradlew.bat test
```

A suíte cobre:

- Estoque e validações de domínio.
- Persistência SQLite.
- Reinicialização da API.
- Concorrência de movimentações.
- Endpoints HTTP e erros.
- CORS.
- Login JWT e perfis.
- Backup, restauração e integridade.
- Auditoria do usuário responsável nas movimentações.
- Métricas operacionais e logs HTTP estruturados.
- Contadores de requisições, respostas e movimentações.
- Cadastro rápido de clientes.

## Regras do domínio

- Existem três oficinas com estoque independente.
- `PECA` usa descrição em CAIXA ALTA no padrão `TIPO + MODELO(S) + MARCA/ESPECIFICAÇÃO`.
- `SERVICO` possui preço fixo e não movimenta estoque.
- Movimentação registra saldo anterior, saldo resultante e data/hora ISO-8601.
- Saída ou ajuste negativo não pode deixar saldo negativo.
- Valores monetários usam `BigDecimal`.

## Histórico das fases

- `905a99c` — início do projeto.
- `aa3e2e0` — API inicial de estoque.
- `d3b53a7` — testes da primeira fase.
- `5d71ef2` — persistência SQLite.
- `113adaa` — integração HTTP e CORS.
- `3dba7e8` — concorrência de movimentações.
- `b783e6b` — autenticação JWT e perfis.
- `ddab957` — backup e restauração administrativa.
- `10e8a81` — auditoria do usuário responsável nas movimentações.
- `bb72ce7` — observabilidade operacional com métricas e logs.
- `adf6ecb` — exportação Prometheus em `/metrics`.
- `213bc38` — cadastro rápido de clientes.
- `e1d76ce` — ajuste dos dados do cliente com email.

## Próxima melhoria recomendada

Próxima melhoria recomendada:

- Pré-cadastro da moto vinculada ao cliente.
- Solicitação de PEÇA ou SERVIÇO no atendimento.
- Rotação e persistência dos logs estruturados.
- Alertas para erros 5xx e inconsistências de estoque.
- Histórico administrativo avançado por oficina e perfil.
- Testes HTTP autenticados com tokens reais.

## Estrutura ainda fora do escopo

Ainda não foram implementados:

- Atendimento e pré-cadastro de clientes.
- Descontos e código de autorização do dono.
- Revisão técnica da moto.
- Geração e envio manual de documentos.
- Faturamento consolidado por oficina.
