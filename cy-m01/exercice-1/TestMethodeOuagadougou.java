import java.util.HashSet;
import java.util.Set;

public final class TestMethodeOuagadougou {
    public static void main(String[] args) {
        MethodeOuagadougou methode = new MethodeOuagadougou();

        String original = "Ouagadougou";
        String protege = methode.proteger(original);
        String deprotege = methode.deproteger(protege);

        if (!original.equals(deprotege)) {
            throw new AssertionError("Echec aller-retour : " + deprotege);
        }

        String testSecondaire = "TestOuagadougou";
        String protegeSecondaire = methode.proteger(testSecondaire);
        String deprotegeSecondaire = methode.deproteger(protegeSecondaire);
        if (!testSecondaire.equals(deprotegeSecondaire)) {
            throw new AssertionError("Echec aller-retour sur TestOuagadougou : " + deprotegeSecondaire);
        }

        Set<Character> images = new HashSet<>();
        for (char c = 'A'; c <= 'Z'; c++) {
            char image = methode.proteger(String.valueOf(c)).charAt(0);
            if (!images.add(image)) {
                throw new AssertionError("Collision detectee sur : " + image);
            }
        }

        System.out.println("OK 1 : " + original + " -> " + protege + " -> " + deprotege);
        System.out.println("OK 2 : " + testSecondaire + " -> " + protegeSecondaire + " -> " + deprotegeSecondaire);
    }
}
