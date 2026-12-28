# Programmes protégés — 0.1.8

Le parcours d'achat et de publication est décrit dans README.md. Le formulaire visible dans la zone de code native est alimenté via NativeForm, un objet qui ne contient que l'identifiant de cible, la version, les champs autorisés et les extraits publics. Le service vérifie le conteneur natif, le propriétaire, la licence et la version à chaque lecture ou sauvegarde ; la validation du lot entier et la compilation précèdent la mutation du programme.

La protection est uniquement un prototype local. En production il faudra une identité authentifiée et un stockage serveur persistant du code, des licences et des manifests, avec autorisation et quotas vérifiés par le moteur GS, des extraits immuables approuvés et un mécanisme officiel de déploiement. Aucun code privé ne doit être transmis par l'éditeur, une sauvegarde de blueprint ou un export client. La séparation vendeur/acheteur simulée ne protège pas contre l'administrateur du jeu solo.
