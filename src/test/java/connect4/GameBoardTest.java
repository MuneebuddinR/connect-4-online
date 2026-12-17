package connect4;

import connect4.common.GameBoard;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameBoardTest {

    @Test
    void discFallsToTheBottomAndStacks() {
        GameBoard b = new GameBoard();
        assertEquals(5, b.drop(3, 1));
        assertEquals(4, b.drop(3, 2));
        assertEquals(1, b.get(5, 3));
        assertEquals(2, b.get(4, 3));
    }

    @Test
    void fullColumnAndOutOfRangeAreRejected() {
        GameBoard b = new GameBoard();
        for (int i = 0; i < GameBoard.ROWS; i++) {
            assertTrue(b.drop(0, 1) >= 0);
        }
        assertTrue(b.isColumnFull(0));
        assertEquals(-1, b.drop(0, 1));
        assertEquals(-1, b.drop(-1, 1));
        assertEquals(-1, b.drop(GameBoard.COLS, 1));
    }

    @Test
    void horizontalWin() {
        GameBoard b = new GameBoard();
        int row = 0;
        for (int c = 0; c < 4; c++) {
            row = b.drop(c, 1);
        }
        assertNotNull(b.winningCells(row, 3));
        assertEquals(8, b.winningCells(row, 3).length);
    }

    @Test
    void threeInARowIsNotAWin() {
        GameBoard b = new GameBoard();
        int row = 0;
        for (int c = 0; c < 3; c++) {
            row = b.drop(c, 1);
        }
        assertNull(b.winningCells(row, 2));
    }

    @Test
    void verticalWin() {
        GameBoard b = new GameBoard();
        int row = 0;
        for (int i = 0; i < 4; i++) {
            row = b.drop(2, 2);
        }
        assertNotNull(b.winningCells(row, 2));
    }

    @Test
    void diagonalWinsInBothDirections() {
        // rising: (5,0) (4,1) (3,2) (2,3)
        GameBoard up = new GameBoard();
        up.drop(0, 1);
        up.drop(1, 2); up.drop(1, 1);
        up.drop(2, 2); up.drop(2, 2); up.drop(2, 1);
        up.drop(3, 2); up.drop(3, 2); up.drop(3, 2);
        int r = up.drop(3, 1);
        assertEquals(2, r);
        assertNotNull(up.winningCells(r, 3));

        // falling: mirror image
        GameBoard down = new GameBoard();
        down.drop(6, 1);
        down.drop(5, 2); down.drop(5, 1);
        down.drop(4, 2); down.drop(4, 2); down.drop(4, 1);
        down.drop(3, 2); down.drop(3, 2); down.drop(3, 2);
        r = down.drop(3, 1);
        assertNotNull(down.winningCells(r, 3));
    }

    @Test
    void mixedColoursDoNotWin() {
        GameBoard b = new GameBoard();
        b.drop(0, 1);
        b.drop(1, 2);
        b.drop(2, 1);
        int row = b.drop(3, 1);
        assertNull(b.winningCells(row, 3));
    }

    @Test
    void fullBoardWithNoWinnerIsADraw() {
        // Column pattern chosen so no four in a row exist anywhere.
        int[][] colours = {
                {1, 1, 2, 2, 1, 1},
                {2, 2, 1, 1, 2, 2},
                {1, 1, 2, 2, 1, 1},
                {2, 2, 1, 1, 2, 2},
                {1, 1, 2, 2, 1, 1},
                {2, 2, 1, 1, 2, 2},
                {1, 1, 2, 2, 1, 1}
        };
        GameBoard b = new GameBoard();
        for (int c = 0; c < GameBoard.COLS; c++) {
            for (int i = 0; i < GameBoard.ROWS; i++) {
                int row = b.drop(c, colours[c][i]);
                assertNull(b.winningCells(row, c), "unexpected win at column " + c);
            }
        }
        assertTrue(b.isFull());
    }
}
