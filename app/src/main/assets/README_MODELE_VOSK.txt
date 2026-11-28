Pour embarquer le modèle français Vosk directement dans l'APK hors-ligne :
1. Téléchargez `vosk-model-small-fr-0.22.zip` depuis https://alphacephei.com/vosk/models
2. Décompressez son contenu dans `app/src/main/assets/model-fr/` de sorte que les dossiers `am/`, `conf/`, `graph/` et `ivector/` soient directement sous `app/src/main/assets/model-fr/`.
3. `VoskSpeechManager` détecte automatiquement `assets/model-fr/` au lancement et le prépare pour la reconnaissance vocale hors-ligne.
