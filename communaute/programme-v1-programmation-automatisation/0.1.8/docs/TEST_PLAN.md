# Plan de test en jeu 0.1.8

Utiliser un monde solo de test et le profil décrit dans README.md.

| Test | Résultat attendu |
|---|---|
| Démarrage avec la 0.1.8 | Aucun crash ; scanner enregistré, contrôleur absent. |
| /programmarket kit | Un scanner de dégâts uniquement. |
| Placer et ouvrir le scanner | Interface, rayon 1–8, actualisation, pas de spam chat. |
| Placer un cargo légèrement endommagé à 7 blocs, scanner réglé à 8 | Cargo visible dans Dégâts, pourcentage et coordonnées ; passer à 6 le retire. |
| Placer de l'armure incomplète isolée, sans machine adjacente | Anomalie incomplet/abîmé détectée ; aucune ancre exigée. |
| Réparer le cargo au soudeur | Il disparaît du rapport au scan suivant. |
| Activer la surveillance puis s'éloigner à 15 blocs | Poursuite toutes les 5 secondes si la zone est chargée ; à plus de 32 blocs, pause. |
| Approcher une frontière de chunks non chargés | Rapport partiel, jamais faussement normal. |
| Vendre un script GS syntaxiquement invalide | Publication refusée sans nouvelle offre. |
| Acheter Diagnostic 1.0 ou 1.1 | Crédit fictif débité et achat disponible. |
| Scripts > Achetés > Installer | Lanceur écrit uniquement sur un bloc vide ou un ancien lanceur. |
| Fermer puis rouvrir le bloc | Zone de code remplacée par les quatre champs publics, dans le véritable écran du bloc. |
| Changer seuil, groupe, alerte, période | Pas de changement tant que le formulaire n'est pas enregistré. |
| Vérifier puis Enregistrer | Vérification sans effet de bord, enregistrement atomique des valeurs valides. |
| Saisir seuil 999 | Refus de la totalité du lot. |
| Exécuter après enregistrement | Le programme natif utilise les valeurs enregistrées ; aucune procédure privée affichée dans l'éditeur. |
| Extraits | Seulement les extraits choisis par le vendeur, en lecture seule. |
| Ouvrir un autre bloc avec un script personnel | Éditeur de code et sauvegarde native inchangés. |
| Changer de version via Scripts | Formulaire de la nouvelle version, champs compatibles conservés. |
| Nouvelle barre Copier/Coller d’un script acheté | Refus avec instruction d’utiliser Scripts ; aucun code privé copié. |
| Copier/Coller un script personnel | Fonction native conservée. |
| Redémarrer le monde | Licences de démo à racheter ; bibliothèque personnelle persistante. |

En cas d'erreur, transmettre les lignes [programme_v1] de latest.log et le crash report éventuel, sans données personnelles.
