public final class MethodeOuagadougou {
    private static final int TAILLE_ALPHABET = 26;

    public String proteger(String texte) {
        return transformer(texte);
    }

    public String deproteger(String texte) {
        return transformer(texte);
    }

    private String transformer(String texte) {
        if (texte == null) {
            return null;
        }
        StringBuilder resultat = new StringBuilder(texte.length());
        for (int i = 0; i < texte.length(); i++) {
            char c = texte.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                int index = c - 'A';
                int miroir = (TAILLE_ALPHABET - 1) - index;
                resultat.append((char) ('A' + miroir));
            } else if (c >= 'a' && c <= 'z') {
                int index = c - 'a';
                int miroir = (TAILLE_ALPHABET - 1) - index;
                resultat.append((char) ('a' + miroir));
            } else {
                resultat.append(c);
            }
        }
        return resultat.toString();
    }
}
