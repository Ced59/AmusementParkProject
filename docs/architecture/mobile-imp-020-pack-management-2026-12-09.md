# IMP-020 — choix du pack, stockage et fraîcheur

Base master après IMP-019 : c4a4b11e701f6a872bde487ce2043d565e243ee8. Recette propriétaire du 09/12/2026, #1443 commentaire 7545089204 : sept résultats observés, pas de 10/10 fictif. La qualification d'un vrai parc reste différée. Tranche locale Dev indépendante, aucune activation serveur.

## Première tranche

Politique commune KMP et tests : scope explicite parc/langue/niveau, uniquement essential (complete non supporté dans l'installateur actuel), offre vérifiée exacte obligatoire, droits/compatibilité actuels, offline refusé, réseau inconnu non autorisé, réseau mesuré avec opt-in, espace signé + réserve locale sans overflow, état de fraîcheur par catégorie et expiration stricte, retrait connu prioritaire, aucune copie hors ligne présentée comme actuelle. Confirmation de suppression liée à l'état exact du registre et refus pendant session de lecture. Ces décisions sont des préconditions, pas des preuves d'autorisation ou d'accès.

## Suite nécessaire avant recette

- Réutiliser IMP-017/018/019 : aucune promesse de vrai pack, faire une recette Dev clairement étiquetée avec manifestes fictifs signés. Les offres réelles nécessitent IMP-015/016.
- Écran de choix explicite langue/niveau/taille/espace et politique Wi-Fi, refus réseau/espace, état prêt/partiel/échec. Ne pas télécharger toutes les variantes. Ne pas simuler une disponibilité d'un autre locale non signé.
- Écran stockage : inventaire exact sous fence, poids des fichiers actifs/précédents et temporaires séparés, retrait/expiration, dates signées et indication de copie non revalidée. Pas de live/routing pour v1 ; politique par catégorie dérivée du manifeste.
- Confirmer la suppression de l'identité exacte, refuser pendant lecture, détacher transactionnellement active/previous sans baisse high-water, puis nettoyer les seuls chemins dérivés et non référencés sous fence. Ne jamais effacer les métadonnées anti-rollback/révocation, le journal, ses références minimales ou outbox. Le reset Dev existant ne constitue pas un mécanisme de suppression utilisateur. La réinstallation à séquence égale exige une politique distincte d'identité exacte non révoquée, à définir/tester avant flux réel ; pas de contournement du high-water.
- Tests communs et tests locaux SQLite, UI en huit langues, lecteur écran, absence d'attente infinie offline, suppression interrompue/session, état modifié entre confirmation et commit. Vrai journal et vrais packs non qualifiés par une fixture synthétique. Nouvel APK uniquement après CI/revue exactes, signature protégée et arrêt pour recette physique.
