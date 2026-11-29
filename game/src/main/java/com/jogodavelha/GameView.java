package com.jogodavelha;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * O jogo inteiro desenhado em pixel art numa grade virtual de 96 px de largura,
 * ampliada por um fator inteiro para os pixels ficarem nítidos.
 */
public class GameView extends View {
    // Paleta
    static final int BG = 0xFF1B1E2B;
    private static final int DARK = 0xFF0E1018;
    private static final int PANEL = 0xFF2A2F45;
    private static final int PANEL_HI = 0xFF3A4163;
    private static final int GRID = 0xFF4A5277;
    private static final int TEXT = 0xFFF4F4F4;
    private static final int MUTED = 0xFF8B93AF;
    private static final int X_COLOR = 0xFF2FD3A1;
    private static final int X_SHADOW = 0xFF16705A;
    private static final int O_COLOR = 0xFFF7931A;
    private static final int O_SHADOW = 0xFF8A4D08;
    private static final int GOLD = 0xFFFFCD4B;
    private static final int WIN_BG = 0xFF5C4F1E;

    private static final int VW = 96;

    private static final String[] SPRITE_X = {
            "##.....##",
            "###...###",
            ".###.###.",
            "..#####..",
            "...###...",
            "..#####..",
            ".###.###.",
            "###...###",
            "##.....##"};
    private static final String[] SPRITE_O = {
            "..#####..",
            ".#######.",
            "###...###",
            "##.....##",
            "##.....##",
            "##.....##",
            "###...###",
            ".#######.",
            "..#####.."};

    private enum Screen { MENU, LEVEL, GAME }

    private static final class Btn {
        final int x, y, w, h;
        final String label;
        final int labelColor;
        final Runnable action;
        final String extra;      // texto adicional (nome do nível)

        Btn(int x, int y, int w, int h, String label, int labelColor, String extra, Runnable action) {
            this.x = x; this.y = y; this.w = w; this.h = h;
            this.label = label; this.labelColor = labelColor; this.extra = extra; this.action = action;
        }

        boolean hit(float vx, float vy) {
            return vx >= x && vx < x + w && vy >= y && vy < y + h;
        }
    }

    private final Paint paint = new Paint();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Ai ai = new Ai();
    private final Random rnd = new Random();
    private final List<Btn> buttons = new ArrayList<>();
    private Btn pressed;

    // Grade virtual
    private int u = 1, ox, oy, vh;

    // Estado
    private Screen screen = Screen.MENU;
    private boolean vsCpu;
    private int level = 5;
    private final int[] board = new int[9];
    private int turn = 1, starter = 1;
    private boolean over, thinking, blinkOn;
    private int[] winLine;
    private int scoreX, scoreO, draws;
    private int gameToken;
    private int boardX, boardY;
    private static final int CELL = 28, LINE = 2;

    private static final int HUMAN = 1, CPU = 2; // contra o computador, você é o X

    public GameView(Context c) {
        super(c);
        paint.setAntiAlias(false);
        setFitsSystemWindows(true);
    }

    // ------------------------------------------------------------ navegação

    /** Volta uma tela; retorna false se já está no menu. */
    boolean back() {
        switch (screen) {
            case GAME: screen = vsCpu ? Screen.LEVEL : Screen.MENU; gameToken++; break;
            case LEVEL: screen = Screen.MENU; break;
            default: return false;
        }
        invalidate();
        return true;
    }

    private void startMatch(boolean cpu, int lvl) {
        vsCpu = cpu;
        level = lvl;
        scoreX = scoreO = draws = 0;
        starter = 1;
        screen = Screen.GAME;
        newRound(false);
    }

    private void newRound(boolean alternate) {
        gameToken++;
        if (alternate) starter = 3 - starter;
        for (int i = 0; i < 9; i++) board[i] = 0;
        turn = starter;
        over = false;
        thinking = false;
        winLine = null;
        invalidate();
        maybeCpuMove();
    }

    private void play(int cell) {
        if (over || board[cell] != 0) return;
        board[cell] = turn;
        winLine = Ai.winLine(board);
        if (winLine != null) {
            over = true;
            if (turn == 1) scoreX++; else scoreO++;
            startBlink();
        } else if (Ai.full(board)) {
            over = true;
            draws++;
        } else {
            turn = 3 - turn;
        }
        invalidate();
        maybeCpuMove();
    }

    private void maybeCpuMove() {
        if (!vsCpu || over || turn != CPU) return;
        thinking = true;
        final int token = gameToken;
        handler.postDelayed(() -> {
            if (token != gameToken || screen != Screen.GAME) return;
            thinking = false;
            int m = ai.move(board.clone(), CPU, level);
            if (m >= 0) play(m);
        }, 450 + rnd.nextInt(350));
        invalidate();
    }

    private void startBlink() {
        final int token = gameToken;
        handler.postDelayed(new Runnable() {
            int n = 0;
            @Override public void run() {
                if (token != gameToken || !over) { blinkOn = false; return; }
                blinkOn = !blinkOn;
                invalidate();
                if (++n < 9) handler.postDelayed(this, 300);
                else { blinkOn = true; invalidate(); }
            }
        }, 0);
    }

    // ------------------------------------------------------------ toque

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float vx = (e.getX() - ox) / (float) u;
        float vy = (e.getY() - oy) / (float) u;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = null;
                for (Btn b : buttons) if (b.hit(vx, vy)) pressed = b;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pressed != null && !pressed.hit(vx, vy)) { pressed = null; invalidate(); }
                return true;
            case MotionEvent.ACTION_UP:
                Btn b = pressed;
                pressed = null;
                if (b != null && b.hit(vx, vy)) {
                    b.action.run();
                } else if (screen == Screen.GAME) {
                    tapBoard(vx, vy);
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = null;
                invalidate();
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void tapBoard(float vx, float vy) {
        if (over || thinking || (vsCpu && turn != HUMAN)) return;
        int size = CELL + LINE;
        int cx = (int) Math.floor((vx - boardX) / size);
        int cy = (int) Math.floor((vy - boardY) / size);
        if (cx < 0 || cx > 2 || cy < 0 || cy > 2) return;
        play(cy * 3 + cx);
    }

    // ------------------------------------------------------------ desenho

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(BG);
        int w = getWidth(), h = getHeight() - getPaddingTop() - getPaddingBottom();
        u = Math.max(1, Math.min(w / VW, h / 180)); // cabe na largura e na altura
        ox = (w - VW * u) / 2;
        vh = h / u;
        oy = getPaddingTop() + (h - vh * u) / 2;
        buttons.clear();
        switch (screen) {
            case MENU: drawMenu(canvas); break;
            case LEVEL: drawLevels(canvas); break;
            case GAME: drawGame(canvas); break;
        }
        for (Btn b : buttons) drawButton(canvas, b);
    }

    private int top(int contentHeight) {
        return Math.max(2, (vh - contentHeight) / 2);
    }

    private void drawMenu(Canvas c) {
        int y = top(150);
        textCenter(c, "JOGO DA", y, 2, TEXT);
        textCenter(c, "VELHA", y + 18, 3, GOLD);

        // Mini tabuleiro decorativo
        int[] demo = {1, 2, 0, 0, 1, 2, 2, 0, 1};
        drawBoard(c, (VW - 50) / 2, y + 48, 16, 1, demo, new int[]{0, 4, 8}, 1);

        int by = y + 108;
        buttons.add(new Btn(2, by, 92, 16, "VS COMPUTADOR", X_COLOR, null,
                () -> { screen = Screen.LEVEL; invalidate(); }));
        buttons.add(new Btn(2, by + 22, 92, 16, "2 JOGADORES", O_COLOR, null,
                () -> startMatch(false, level)));
    }

    private void drawLevels(Canvas c) {
        int y = top(172);
        textCenter(c, "DIFICULDADE", y, 1, GOLD);
        textCenter(c, "ESCOLHA O NIVEL", y + 11, 1, MUTED);
        int by = y + 24;
        for (int i = 1; i <= 10; i++) {
            final int lvl = i;
            String num = (i < 10 ? " " : "") + i;
            buttons.add(new Btn(4, by, 88, 11, num, levelColor(i), Ai.LEVEL_NAMES[i - 1],
                    () -> startMatch(true, lvl)));
            by += 13;
        }
        buttons.add(new Btn(28, by + 4, 40, 13, "VOLTAR", MUTED, null, this::back));
    }

    private void drawGame(Canvas c) {
        int y = top(166);
        String left = vsCpu ? "VOCE" : "X";
        String right = vsCpu ? "CPU" : "O";
        textAt(c, left, 16 - PixelFont.width(left, 1) / 2, y, 1, X_COLOR);
        textAt(c, "VELHA", 48 - PixelFont.width("VELHA", 1) / 2, y, 1, MUTED);
        textAt(c, right, 80 - PixelFont.width(right, 1) / 2, y, 1, O_COLOR);
        drawNumber(c, scoreX, 16, y + 10);
        drawNumber(c, draws, 48, y + 10);
        drawNumber(c, scoreO, 80, y + 10);

        String info = vsCpu ? "NIVEL " + level + " - " + Ai.LEVEL_NAMES[level - 1] : "2 JOGADORES";
        textCenter(c, info, y + 30, 1, MUTED);

        boardX = 4;
        boardY = y + 42;
        drawBoard(c, boardX, boardY, CELL, LINE, board, over && blinkOn ? winLine : null, 2);

        String status;
        int color;
        if (over) {
            int win = winLine == null ? 0 : board[winLine[0]];
            if (win == 0) { status = "DEU VELHA!"; color = GOLD; }
            else if (vsCpu) { status = win == HUMAN ? "VOCE VENCEU!" : "CPU VENCEU!"; color = win == 1 ? X_COLOR : O_COLOR; }
            else { status = (win == 1 ? "X" : "O") + " VENCEU!"; color = win == 1 ? X_COLOR : O_COLOR; }
        } else if (vsCpu) {
            status = turn == HUMAN ? "SUA VEZ" : "CPU PENSANDO...";
            color = turn == 1 ? X_COLOR : O_COLOR;
        } else {
            status = "VEZ DO " + (turn == 1 ? "X" : "O");
            color = turn == 1 ? X_COLOR : O_COLOR;
        }
        textCenter(c, status, boardY + 3 * CELL + 2 * LINE + 7, 1, color);

        int by = boardY + 3 * CELL + 2 * LINE + 21;
        buttons.add(new Btn(4, by, 28, 15, "MENU", MUTED, null, () -> {
            gameToken++;
            screen = Screen.MENU;
            invalidate();
        }));
        buttons.add(new Btn(36, by, 56, 15, over ? "DE NOVO" : "REINICIAR", over ? GOLD : TEXT, null,
                () -> newRound(true)));
    }

    private void drawNumber(Canvas c, int n, int cx, int y) {
        String s = String.valueOf(n);
        textAt(c, s, cx - PixelFont.width(s, 2) / 2, y, 2, TEXT);
    }

    private void drawBoard(Canvas c, int bx, int by, int cell, int line, int[] b, int[] highlight, int spriteScale) {
        int size = 3 * cell + 2 * line;
        // Linhas da grade com um pixel de brilho
        for (int k = 1; k <= 2; k++) {
            int p = k * cell + (k - 1) * line;
            rect(c, bx + p, by, line, size, GRID);
            rect(c, bx, by + p, size, line, GRID);
        }
        if (highlight != null) {
            for (int i : highlight) {
                int cx = bx + (i % 3) * (cell + line);
                int cy = by + (i / 3) * (cell + line);
                rect(c, cx, cy, cell, cell, WIN_BG);
            }
        }
        int sp = 9 * spriteScale;
        for (int i = 0; i < 9; i++) {
            if (b[i] == 0) continue;
            int cx = bx + (i % 3) * (cell + line) + (cell - sp) / 2;
            int cy = by + (i / 3) * (cell + line) + (cell - sp) / 2;
            if (b[i] == 1) sprite(c, SPRITE_X, cx, cy, spriteScale, X_COLOR, X_SHADOW);
            else sprite(c, SPRITE_O, cx, cy, spriteScale, O_COLOR, O_SHADOW);
        }
    }

    private void drawButton(Canvas c, Btn b) {
        boolean down = b == pressed;
        int y = b.y + (down ? 1 : 0);
        if (!down) rect(c, b.x + 1, b.y + b.h, b.w - 2, 1, DARK);           // sombra
        rect(c, b.x + 1, y, b.w - 2, b.h, MUTED);                            // borda com cantos recortados
        rect(c, b.x, y + 1, b.w, b.h - 2, MUTED);
        rect(c, b.x + 1, y + 1, b.w - 2, b.h - 2, down ? PANEL_HI : PANEL);  // miolo
        rect(c, b.x + 1, y + 1, b.w - 2, 1, PANEL_HI);                       // brilho no topo
        int ty = y + (b.h - PixelFont.H) / 2;
        if (b.extra == null) {
            textAt(c, b.label, b.x + (b.w - PixelFont.width(b.label, 1)) / 2, ty, 1, b.labelColor);
        } else {
            textAt(c, b.label, b.x + 4, ty, 1, b.labelColor);
            textAt(c, b.extra, b.x + 4 + 3 * PixelFont.ADV, ty, 1, TEXT);
        }
    }

    private static int levelColor(int lvl) {
        float t = (lvl - 1) / 9f;
        int a = t < 0.5f ? X_COLOR : GOLD;
        int z = t < 0.5f ? GOLD : 0xFFFF5C6C;
        float k = t < 0.5f ? t * 2 : (t - 0.5f) * 2;
        int r = (int) (((a >> 16) & 255) * (1 - k) + ((z >> 16) & 255) * k);
        int g = (int) (((a >> 8) & 255) * (1 - k) + ((z >> 8) & 255) * k);
        int bl = (int) ((a & 255) * (1 - k) + (z & 255) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    // ------------------------------------------------------------ primitivas

    private void rect(Canvas c, int x, int y, int w, int h, int color) {
        paint.setColor(color);
        c.drawRect(ox + x * u, oy + y * u, ox + (x + w) * u, oy + (y + h) * u, paint);
    }

    private void sprite(Canvas c, String[] rows, int x, int y, int scale, int color, int shadow) {
        for (int pass = 0; pass < 2; pass++) {
            int off = pass == 0 ? scale : 0;
            int col = pass == 0 ? shadow : color;
            for (int r = 0; r < rows.length; r++) {
                for (int k = 0; k < rows[r].length(); k++) {
                    if (rows[r].charAt(k) == '#') rect(c, x + k * scale + off, y + r * scale + off, scale, scale, col);
                }
            }
        }
    }

    private void textCenter(Canvas c, String s, int y, int scale, int color) {
        textAt(c, s, (VW - PixelFont.width(s, scale)) / 2, y, scale, color);
    }

    /** Texto pixelado com sombra de 1 pixel (na escala). */
    private void textAt(Canvas c, String s, int x, int y, int scale, int color) {
        for (int pass = 0; pass < 2; pass++) {
            int off = pass == 0 ? scale : 0;
            int col = pass == 0 ? DARK : color;
            int cx = x;
            for (int i = 0; i < s.length(); i++) {
                String[] g = PixelFont.glyph(s.charAt(i));
                if (g != null) {
                    for (int r = 0; r < PixelFont.H; r++) {
                        for (int k = 0; k < PixelFont.W; k++) {
                            if (g[r].charAt(k) == '#') rect(c, cx + k * scale + off, y + r * scale + off, scale, scale, col);
                        }
                    }
                }
                cx += PixelFont.ADV * scale;
            }
        }
    }
}
