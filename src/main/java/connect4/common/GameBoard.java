package connect4.common;

import java.util.ArrayList;
import java.util.List;

/** The rules of Connect 4 on a 6 x 7 grid. Row 0 is the top, row 5 the bottom. */
public class GameBoard {
    public static final int ROWS = 6;
    public static final int COLS = 7;
    public static final int EMPTY = 0;

    private static final int[][] DIRECTIONS = {{0, 1}, {1, 0}, {1, 1}, {1, -1}};

    private final int[][] cells = new int[ROWS][COLS];

    public int get(int row, int col) {
        return cells[row][col];
    }

    public boolean isColumnFull(int col) {
        return cells[0][col] != EMPTY;
    }

    public boolean isFull() {
        for (int c = 0; c < COLS; c++) {
            if (!isColumnFull(c)) {
                return false;
            }
        }
        return true;
    }

    /** Drops a disc for {@code player} (1 or 2). Returns the row it landed in, or -1 if the move is not allowed. */
    public int drop(int col, int player) {
        if (col < 0 || col >= COLS || player <= 0) {
            return -1;
        }
        for (int r = ROWS - 1; r >= 0; r--) {
            if (cells[r][col] == EMPTY) {
                cells[r][col] = player;
                return r;
            }
        }
        return -1;
    }

    /**
     * If the disc at (row, col) is part of four or more in a line, returns every cell of that line
     * as row,col,row,col,... Otherwise returns null.
     */
    public int[] winningCells(int row, int col) {
        int player = cells[row][col];
        if (player == EMPTY) {
            return null;
        }
        for (int[] d : DIRECTIONS) {
            List<int[]> line = new ArrayList<>();
            line.add(new int[]{row, col});
            for (int sign = -1; sign <= 1; sign += 2) {
                int r = row + sign * d[0];
                int c = col + sign * d[1];
                while (inBounds(r, c) && cells[r][c] == player) {
                    line.add(new int[]{r, c});
                    r += sign * d[0];
                    c += sign * d[1];
                }
            }
            if (line.size() >= 4) {
                int[] flat = new int[line.size() * 2];
                for (int i = 0; i < line.size(); i++) {
                    flat[2 * i] = line.get(i)[0];
                    flat[2 * i + 1] = line.get(i)[1];
                }
                return flat;
            }
        }
        return null;
    }

    private static boolean inBounds(int r, int c) {
        return r >= 0 && r < ROWS && c >= 0 && c < COLS;
    }
}
