package com.jogodavelha;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Jogador computador com 10 níveis de dificuldade (1 = muito fácil, 10 = invencível). */
final class Ai {
    static final String[] LEVEL_NAMES = {
            "NOVATO", "INICIANTE", "APRENDIZ", "CASUAL", "MEDIO",
            "ESPERTO", "HABIL", "EXPERT", "MESTRE", "INVENCIVEL"
    };
    /** Chance de fazer uma jogada aleatória em vez da melhor, por nível. */
    private static final double[] MISTAKE = {0.90, 0.75, 0.62, 0.50, 0.40, 0.30, 0.21, 0.13, 0.06, 0.0};

    static final int[][] LINES = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8},
            {0, 3, 6}, {1, 4, 7}, {2, 5, 8},
            {0, 4, 8}, {2, 4, 6}
    };

    private final Random rnd = new Random();

    /** Retorna a jogada (0..8) do jogador {@code me} no nível 1..10. */
    int move(int[] b, int me, int level) {
        int opp = 3 - me;
        List<Integer> empty = empties(b);
        if (empty.isEmpty()) return -1;
        // Tabuleiro vazio: com jogo perfeito toda casa leva ao empate; sorteia sem calcular.
        if (empty.size() == 9) return empty.get(rnd.nextInt(9));

        // A partir do nível 3, nunca perde uma vitória imediata.
        if (level >= 3) {
            int w = finishing(b, me);
            if (w >= 0) return w;
        }
        // A partir do nível 5, sempre bloqueia uma vitória imediata do adversário.
        if (level >= 5) {
            int block = finishing(b, opp);
            if (block >= 0) return block;
        }
        if (rnd.nextDouble() < MISTAKE[level - 1]) {
            return empty.get(rnd.nextInt(empty.size()));
        }
        // Jogada perfeita (minimax), sorteando entre as igualmente boas.
        int best = Integer.MIN_VALUE;
        List<Integer> bestMoves = new ArrayList<>();
        for (int m : empty) {
            b[m] = me;
            int score = -negamax(b, opp, 1);
            b[m] = 0;
            if (score > best) { best = score; bestMoves.clear(); }
            if (score == best) bestMoves.add(m);
        }
        return bestMoves.get(rnd.nextInt(bestMoves.size()));
    }

    /** Pontuação do ponto de vista de {@code turn}; vitórias mais rápidas valem mais. */
    private int negamax(int[] b, int turn, int depth) {
        int w = winner(b);
        if (w != 0) return w == turn ? 10 - depth : depth - 10;
        if (full(b)) return 0;
        int best = Integer.MIN_VALUE;
        for (int i = 0; i < 9; i++) {
            if (b[i] != 0) continue;
            b[i] = turn;
            best = Math.max(best, -negamax(b, 3 - turn, depth + 1));
            b[i] = 0;
        }
        return best;
    }

    private static int finishing(int[] b, int p) {
        for (int[] l : LINES) {
            int cnt = 0, free = -1;
            for (int i : l) {
                if (b[i] == p) cnt++;
                else if (b[i] == 0) free = i;
            }
            if (cnt == 2 && free >= 0) return free;
        }
        return -1;
    }

    static List<Integer> empties(int[] b) {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < 9; i++) if (b[i] == 0) l.add(i);
        return l;
    }

    static int winner(int[] b) {
        int[] l = winLine(b);
        return l == null ? 0 : b[l[0]];
    }

    static int[] winLine(int[] b) {
        for (int[] l : LINES) {
            if (b[l[0]] != 0 && b[l[0]] == b[l[1]] && b[l[1]] == b[l[2]]) return l;
        }
        return null;
    }

    static boolean full(int[] b) {
        for (int v : b) if (v == 0) return false;
        return true;
    }
}
