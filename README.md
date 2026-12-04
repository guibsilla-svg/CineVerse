# CineVerso

Aplicativo Android para organizar filmes e séries, acompanhar progresso, descobrir títulos e compartilhar indicações.

## Tecnologias
- Kotlin e Jetpack Compose
- Room / SQLite para a coleção local
- TMDB para catálogo, metadados e avaliações públicas
- Coil para carregamento de imagens
- WorkManager para verificações agendadas de estreias e episódios
- GitHub Actions para validação, compilação e distribuição de APKs

## Recursos principais
- Minha Lista com estados Quero Assistir, Tô Assistindo e Já Assisti
- Acompanhamento de temporadas e episódios
- Pesquisa e exploração de filmes, séries e franquias
- Franquias e organização da coleção
- Recomendações e perfil de gosto local no CineVerso Intelligence
- Roleta para escolher o que assistir
- Alertas de estreias e episódios, conforme permissões e disponibilidade do TMDB
- Cartões de indicação compartilháveis
- Backup JSON exportável
- Dados da coleção e preferências mantidos no aparelho, com suporte ao backup Android configurado

## Desenvolvimento e validação
A branch `feature/cineverso-intelligence` possui validação automatizada em `.github/workflows/feature-validation.yml`. O workflow executa testes unitários e compila o APK debug, disponibilizando o artefato `cineverso-feature-debug-apk`.

A branch `main` possui o fluxo de release em `.github/workflows/android.yml`. A publicação de uma versão assinada depende dos segredos de assinatura configurados no GitHub Actions:
- `CINEVERSE_KEYSTORE_BASE64`
- `CINEVERSE_STORE_PASSWORD`
- `CINEVERSE_KEY_ALIAS`
- `CINEVERSE_KEY_PASSWORD`

A validação automatizada confirma testes unitários e compilação. Ela não substitui testes de instalação, atualização e uso real em aparelhos Android.

## TMDB
Este produto utiliza a API do TMDB, mas não é endossado nem certificado pelo TMDB. As avaliações exibidas são as avaliações públicas do TMDB. Consulte os termos de uso e requisitos de atribuição do TMDB antes de distribuir o aplicativo, especialmente em contexto comercial.

## Estado da entrega
O desenvolvimento da próxima geração está isolado em uma pull request em draft. Não mescle nem publique a branch de desenvolvimento como versão estável sem concluir a revisão final, validar a assinatura e executar testes de instalação/atualização em aparelho.
