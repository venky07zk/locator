package org.example;

public class PythagoreanMatcher {
    public record MatchResult(int userNumber, int partnerNumber, int matchPercent, String label) {}

    public static int nameNumber(String name) {
        int sum = 0;
        for (char c : name.toUpperCase().toCharArray()) {
            if (c >= 'A' && c <= 'Z') {
                sum += ((c - 'A') % 9) + 1; // A=1..I=9, J=1..R=9, S=1..Z=8
            }
        }
        if (sum == 0) {
            return 0;
        }
        while (sum > 9 && sum != 11 && sum != 22) {
            sum = digitSum(sum);
        }
        return sum;
    }

    public static MatchResult calculate(String userName, String partnerName) {
        int a = nameNumber(userName);
        int b = nameNumber(partnerName);
        int diff = Math.abs(a - b);
        int percent = Math.max(35, 100 - (diff * 9));

        String label = switch (diff) {
            case 0 -> "Strong Harmony";
            case 1, 2 -> "Great Vibe";
            case 3, 4 -> "Balanced Match";
            default -> "Opposites Attract";
        };
        return new MatchResult(a, b, percent, label);
    }

    private static int digitSum(int n) {
        int s = 0;
        while (n > 0) {
            s += n % 10;
            n /= 10;
        }
        return s;
    }
}