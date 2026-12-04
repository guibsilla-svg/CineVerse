# CineVerso — Backup e restauração

## Formato

O backup é um arquivo JSON versionado (`cineverso-backup`, schema 1). O conteúdo inclui:
- itens da Minha Lista, estados, avaliações, datas e progresso detalhado por episódio;
- favoritos e franquias ignoradas;
- preferências de organização da tela inicial;
- feedbacks e metadados locais usados pelo Intelligence.

A chave da API TMDB, dados de instalação/atualização e caches temporários não são exportados.

## Integridade e validação

O conteúdo recebe uma soma SHA-256. Antes de qualquer gravação no banco, o importador valida o formato, a versão, a soma de integridade, o limite de 25 MB, o formato dos registros, os títulos e os tipos de mídia. Arquivos inválidos são rejeitados.

## Restauração sem perda

A restauração é uma mesclagem:
- itens TMDB são identificados por ID TMDB + tipo;
- itens locais sem ID TMDB são identificados por título + tipo;
- itens correspondentes recebem os dados do backup, mantendo o ID local atual;
- itens ausentes são inseridos com novos IDs locais;
- favoritos são remapeados para os IDs locais resultantes;
- conjuntos de preferências e feedbacks são combinados com os dados existentes.

As alterações da coleção são executadas em uma transação Room. A restauração não executa limpeza ou exclusão de itens que existam apenas no aparelho atual.

## Limites conhecidos

O arquivo é JSON legível e não é criptografado. Deve ser guardado em local privado e confiável. A restauração entre versões futuras deve manter migrações explícitas do schema de backup; versões desconhecidas são rejeitadas.