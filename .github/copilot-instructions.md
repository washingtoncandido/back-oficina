# Instruções do Projeto — Backend das 3 Oficinas de Moto (Kotlin + Gradle)

## 1. Visão Geral e Arquitetura
- **Objetivo do sistema:** Sistema em **Kotlin + Gradle** (`build.gradle.kts`) para **3 oficinas de moto**, cada uma com seu próprio estoque e localização física.
- **Papel do backend (API):** API HTTP leve em **Ktor** funcionando como ponto central para que o app desktop das 3 lojas consulte o estoque e registre movimentações em tempo real, evitando conflito de saldo entre unidades.
- **Arquitetura em camadas leves (obrigatória):**
    - `model/`: entidades de domínio, enums, validações próprias do modelo e DTOs de entrada/saída. Não deve importar Ktor, banco de dados nem detalhes de HTTP.
    - `repository/`: interfaces de acesso a dados e implementações (começando simples/em memória para andar rápido e preparada para evoluir para banco relacional sem quebrar `service/` nem `routes/`).
    - `service/`: regras de negócio, validações e fluxo das operações. Depende apenas de `model/` e das interfaces de `repository/`, sem conhecer detalhes de Ktor/HTTP.
    - `routes/` (ou `http/`): rotas REST, validação básica de entrada HTTP, chamada ao `service/` e retorno de status HTTP e JSON.

## 2. Idioma e Padrão de Nomes
- **Código em inglês:** Escreva nomes de classes, `data class`, `enum`, propriedades, funções, pacotes, DTOs e rotas REST em inglês (ex.: `Workshop`, `CatalogItem`, `ItemType`, `WorkshopStock`, `StockMovement`, `MovementType`, `StockRepository`, `InMemoryStockRepository`, `StockService`).
- **Explicações e textos em português:** Sempre responda e explique em **português**. Mantenha as regras de domínio claras (como descrições em **CAIXA ALTA** para peças no padrão `TIPO + MODELO(S) + MARCA/ESPECIFICAÇÃO` e distinção entre `PECA` e `SERVICO`).

## 3. Regras de Domínio e Escopo Futuro do Sistema
- **3 oficinas:** Existem 3 oficinas com estoque independente e localização própria. As consultas de estoque devem retornar os saldos nas 3 unidades permitindo destacar a oficina atual.
- **Catálogo (`PECA` vs `SERVICO`):**
    - `PECA`: tem preço próprio (`BigDecimal`), movimenta estoque e usa descrição em **CAIXA ALTA** (`TIPO DA PEÇA + MODELO(S) DA MOTO + MARCA/ESPECIFICAÇÃO`, ex.: `BIELA FAZER 150 / XTZ 150 CROSSER AUDAX`, `ROLAMENTO 6305 ZZ C3 TKN`).
    - `SERVICO`: tem preço fixo e **não** movimenta estoque.
- **Integridade das movimentações de estoque:**
    - Suporta entrada, saída e ajuste (`IN`, `OUT`, `ADJUSTMENT` / `ENTRADA`, `SAIDA`, `AJUSTE`).
    - Impede movimentação de estoque para itens do tipo `SERVICO`.
    - Não permite saldo negativo indevido e registra `StockMovement` com saldo anterior, saldo resultante e data/hora (ISO-8601).
- **Outras partes do sistema (apenas para quando forem pedidas):**
    - Atendimento e pré-cadastro rápido do cliente (`nome`, `contato 1` e `contato 2`).
    - Descontos: vendedor até `5%`; dono da loja libera descontos maiores por meio de `código`.
    - Revisão: mecânico avalia a moto para montar orçamento de serviço.
    - Documento: sistema gera o documento e o envio é feito manualmente pelo usuário.
    - Faturamento: visão consolidada e por oficina, separando peças e serviços.
- **Pontos ainda em aberto:** Momento exato da baixa de estoque, regras de transferência entre oficinas e formato final do documento ainda podem mudar e não devem ser travados à força antes da hora.

## 4. Qualidade, API e Erros
- **Status HTTP e erros padronizados:** Use status adequados (`200` / `201` quando der certo, `400` para dados/parâmetros inválidos, `404` quando não achar, `409` ou `422` para regra de negócio ou saldo insuficiente) com JSON de erro simples e padrão (`code`, `message`).
- **Dinheiro e datas:** Use `BigDecimal` para valores monetários e formato padrão ISO-8601 para datas/horas.
- **Código limpo e modular:** Faça funções curtas e focadas. Evite classes gigantes, código repetido e regra de negócio jogada dentro das rotas.
- **Testabilidade:** Mantenha `service/` puro para facilitar testes sem precisar subir servidor HTTP.

## 5. Escopo e Conduta do Agente
- **Apenas o pedido atual:** Faça **somente** o que foi pedido na tarefa atual. Não crie módulos ou rotas antecipadas de atendimento, descontos, revisão, documento manual ou faturamento sem pedir antes.
- **Sem bagunça de pastas:** Não crie pastas ou arquivos extras desnecessários fora da tarefa atual.
- **Respostas diretas:** Seja objetivo, entregue código Kotlin limpo e explique de forma curta em português.