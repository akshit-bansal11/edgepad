using System.Numerics;
using Edgepad.Annotation;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// The stroke model on its own: which PEN frames and tool changes a session accepts, and the geometry the
/// overlay and the export both draw from. No window, no bitmap.
/// </summary>
public sealed class StrokeBoardTests
{
    private const byte Up = 0;
    private const byte Down = 1;
    private const byte Move = 2;

    private static StrokeBoard Started(BoardMode mode = BoardMode.Annotate)
    {
        var board = new StrokeBoard();
        board.Begin(mode);
        return board;
    }

    private static void Draw(StrokeBoard board, ushort fromX, ushort fromY, ushort toX, ushort toY)
    {
        Assert.True(board.Pen(fromX, fromY, Down));
        Assert.True(board.Pen(toX, toY, Move));
        Assert.True(board.Pen(toX, toY, Up));
    }

    [Fact]
    public void ErasedInkIsForgottenPastABoardsWorth()
    {
        var board = Started();
        var rounds = (StrokeBoard.MaxPointsPerBoard / StrokeBoard.MaxPointsPerStroke) + 2;
        for (var round = 0; round < rounds; round++)
        {
            Assert.True(board.SetTool(StrokeTool.Pen));
            Assert.True(board.Pen(100, 100, Down));
            for (var point = 1; point < StrokeBoard.MaxPointsPerStroke; point++)
            {
                board.Pen(100, 100, Move);
            }

            board.Pen(100, 100, Up);
            Assert.True(board.SetTool(StrokeTool.Eraser));
            Draw(board, 100, 100, 100, 100);
            Assert.Empty(board.Strokes);
        }

        Assert.InRange(board.UndoSteps, 1, (rounds * 2) - 1);
        Assert.True(board.Undo());
        Assert.Single(board.Strokes);
    }

    [Fact]
    public void ActionsBeginEndAndPickTools()
    {
        var board = new StrokeBoard();

        Assert.False(board.Apply(ActionId.ToolArrow));
        Assert.True(board.Apply(ActionId.AnnotateBegin));
        Assert.Equal(BoardMode.Annotate, board.Mode);
        Assert.True(board.Apply(ActionId.ToolArrow));
        Assert.Equal(StrokeTool.Arrow, board.Tool);
        Assert.True(board.Apply(ActionId.AnnotateEnd));
        Assert.Equal(BoardMode.Off, board.Mode);
    }

    [Fact]
    public void SigningTakesOnlyThePenAndEndsLikeAnnotating()
    {
        var board = new StrokeBoard();

        Assert.True(board.Apply(ActionId.SignBegin));
        Assert.Equal(BoardMode.Sign, board.Mode);
        Assert.False(board.Apply(ActionId.ToolHighlighter));
        Assert.True(board.Apply(ActionId.ToolPen));
        Assert.True(board.Apply(ActionId.AnnotateEnd));
        Assert.Equal(BoardMode.Off, board.Mode);
    }

    [Fact]
    public void AnActionThatIsNotTheBoardsIsDropped()
    {
        var board = Started();

        Assert.False(board.Apply(ActionId.SignSave));
        Assert.Equal(BoardMode.Annotate, board.Mode);
    }

    [Fact]
    public void ANewBoardIsOffAndAcceptsNothing()
    {
        var board = new StrokeBoard();

        Assert.Equal(BoardMode.Off, board.Mode);
        Assert.False(board.Pen(1, 1, Down));
        Assert.False(board.SetTool(StrokeTool.Pen));
        Assert.False(board.Undo());
        Assert.False(board.Clear());
        Assert.Empty(board.Strokes);
        Assert.Null(board.Active);
    }

    [Fact]
    public void ADownMoveUpIsOneStrokeAndIsFinishedOnlyOnTheUp()
    {
        var board = Started();

        Assert.True(board.Pen(10, 20, Down));
        Assert.True(board.Pen(30, 40, Move));
        Assert.Empty(board.Strokes);
        Assert.NotNull(board.Active);

        Assert.True(board.Pen(50, 60, Up));

        Assert.Null(board.Active);
        var stroke = Assert.Single(board.Strokes);
        Assert.Equal(new[] { new NormPoint(10, 20), new NormPoint(30, 40), new NormPoint(50, 60) }, stroke.Points);
    }

    [Theory]
    [InlineData(Move)]
    [InlineData(Up)]
    public void AMoveOrUpWithNoFingerDownIsDropped(byte state)
    {
        var board = Started();

        Assert.False(board.Pen(5, 5, state));
        Assert.Empty(board.Strokes);
        Assert.Null(board.Active);
    }

    [Theory]
    [InlineData(3)]
    [InlineData(7)]
    [InlineData(255)]
    public void AStateThatIsNotUpDownOrMoveIsDroppedEvenMidStroke(byte state)
    {
        var board = Started();
        Assert.True(board.Pen(1, 1, Down));

        Assert.False(board.Pen(2, 2, state));

        Assert.Single(board.Active!.Points);
    }

    [Fact]
    public void ADownWhileOneIsOpenFinishesTheOpenOneFirst()
    {
        var board = Started();
        Assert.True(board.Pen(1, 1, Down));
        Assert.True(board.Pen(2, 2, Move));

        Assert.True(board.Pen(9, 9, Down));

        Assert.Equal(2, Assert.Single(board.Strokes).Points.Count);
        Assert.Equal(new NormPoint(9, 9), Assert.Single(board.Active!.Points));
    }

    [Fact]
    public void AStrokeIsCappedRatherThanGrowingWithoutEnd()
    {
        var board = Started();
        Assert.True(board.Pen(0, 0, Down));
        for (var i = 1; i < StrokeBoard.MaxPointsPerStroke; i++)
        {
            Assert.True(board.Pen(1, 1, Move));
        }

        Assert.False(board.Pen(2, 2, Move));
        Assert.Equal(StrokeBoard.MaxPointsPerStroke, board.Active!.Points.Count);
    }

    [Fact]
    public void TheWholeBoardIsCappedAndUndoMakesRoom()
    {
        var board = Started();
        var strokes = 0;
        while (board.Pen(0, 0, Down))
        {
            var points = 1;
            while (points < StrokeBoard.MaxPointsPerStroke && board.Pen(1, 1, Move))
            {
                points++;
            }

            Assert.True(board.Pen(2, 2, Up));
            strokes++;
            Assert.True(strokes <= (StrokeBoard.MaxPointsPerBoard / StrokeBoard.MaxPointsPerStroke) + 1);
        }

        Assert.True(board.Undo());
        Assert.True(board.Pen(0, 0, Down));
    }

    [Fact]
    public void AToolChangeMidStrokeAppliesToTheNextStroke()
    {
        var board = Started();
        Assert.True(board.Pen(1, 1, Down));

        Assert.True(board.SetTool(StrokeTool.Rectangle));
        Assert.True(board.SetColour(2));
        Assert.True(board.Pen(2, 2, Up));
        Assert.True(board.Pen(3, 3, Down));

        Assert.Equal(StrokeTool.Pen, board.Strokes[0].Tool);
        Assert.Equal(0x000000, board.Strokes[0].Rgb);
        Assert.Equal(StrokeTool.Rectangle, board.Active!.Tool);
        Assert.Equal(0xFF3B30, board.Active.Rgb);
    }

    [Theory]
    [InlineData(1)]
    [InlineData(2)]
    [InlineData(3)]
    [InlineData(4)]
    [InlineData(5)]
    public void SigningAcceptsOnlyThePenTool(int toolId)
    {
        var tool = (StrokeTool)toolId;
        var board = Started(BoardMode.Sign);

        Assert.False(board.SetTool(tool));
        Assert.True(board.SetTool(StrokeTool.Pen));
    }

    [Theory]
    [InlineData(0)]
    [InlineData(1)]
    [InlineData(2)]
    [InlineData(3)]
    [InlineData(4)]
    [InlineData(5)]
    public void AnnotatingAcceptsEveryTool(int toolId)
    {
        var tool = (StrokeTool)toolId;
        var board = Started();

        Assert.True(board.SetTool(tool));
        Assert.Equal(tool, board.Tool);
    }

    [Fact]
    public void ABeginStartsOnThePenWhateverTheLastSessionLeftSelected()
    {
        var board = Started();
        Assert.True(board.SetTool(StrokeTool.Ellipse));

        board.Begin(BoardMode.Sign);

        Assert.Equal(StrokeTool.Pen, board.Tool);
    }

    [Theory]
    [InlineData(0, true)]
    [InlineData(7, true)]
    [InlineData(8, false)]
    [InlineData(-1, false)]
    public void OnlyAPaletteIndexSetsTheColour(int index, bool accepted)
    {
        var board = Started();

        Assert.Equal(accepted, board.SetColour(index));
        Assert.Equal(accepted ? Palette.Colour(index) : 0x000000, board.Style.Rgb);
    }

    [Theory]
    [InlineData(0, false)]
    [InlineData(1, true)]
    [InlineData(5, true)]
    [InlineData(20, true)]
    [InlineData(100, true)]
    [InlineData(101, false)]
    [InlineData(255, false)]
    public void OnlyOneToOneHundredSetsTheWidth(int width, bool accepted)
    {
        var board = Started();

        Assert.Equal(accepted, board.SetWidth(width));
        Assert.Equal(accepted ? width : PenStyle.DefaultWidth, board.Style.Width);
    }

    [Theory]
    [InlineData(0, false)]
    [InlineData(9, false)]
    [InlineData(10, true)]
    [InlineData(35, true)]
    [InlineData(100, true)]
    [InlineData(101, false)]
    public void OnlyTenToOneHundredSetsTheOpacity(int opacity, bool accepted)
    {
        var board = Started();

        Assert.Equal(accepted, board.SetOpacity(opacity));
        Assert.Equal(accepted ? opacity : PenStyle.DefaultOpacity, board.Style.Opacity);
    }

    [Fact]
    public void AnRgbReplacesThePaletteColourAndAPaletteIndexReplacesAnRgb()
    {
        var board = Started();

        Assert.True(board.SetRgb(0x123456));
        Assert.Equal(0x123456, board.Style.Rgb);
        Assert.True(board.SetColour(1));
        Assert.Equal(0xFFFFFF, board.Style.Rgb);
        Assert.False(board.SetRgb(0x1000000));
        Assert.False(board.SetRgb(-1));
        Assert.Equal(0xFFFFFF, board.Style.Rgb);
    }

    [Fact]
    public void AStrokeKeepsTheStyleItStartedWithWhateverIsSetLater()
    {
        var board = Started();
        Assert.True(board.SetRgb(0xABCDEF));
        Assert.True(board.SetWidth(60));
        Assert.True(board.SetOpacity(40));
        Assert.True(board.Pen(1, 1, Down));

        Assert.True(board.SetRgb(0x010203));
        Assert.True(board.SetWidth(10));
        Assert.True(board.SetOpacity(90));
        Assert.True(board.Pen(2, 2, Up));
        Assert.True(board.Pen(3, 3, Down));

        Assert.Equal(new PenStyle(0xABCDEF, 60, 40), board.Strokes[0].Style);
        Assert.Equal(new PenStyle(0x010203, 10, 90), board.Active!.Style);
    }

    [Fact]
    public void TheStyleSurvivesABeginAndSoDoesTheColourAlwaysHave()
    {
        var board = Started();
        Assert.True(board.SetRgb(0xABCDEF));
        Assert.True(board.SetWidth(60));

        board.Begin(BoardMode.Sign);

        Assert.Equal(new PenStyle(0xABCDEF, 60, PenStyle.DefaultOpacity), board.Style);
    }

    [Theory]
    [InlineData("000000", 0x000000)]
    [InlineData("FF3B30", 0xFF3B30)]
    [InlineData("ff3b30", 0xFF3B30)]
    [InlineData("aBcDeF", 0xABCDEF)]
    [InlineData("FFFFFF", 0xFFFFFF)]
    public void SixHexDigitsOfEitherCaseParseAsAnRgb(string text, int expected)
    {
        Assert.True(PenStyle.TryParseRgb(text, out var rgb));
        Assert.Equal(expected, rgb);
    }

    [Theory]
    [InlineData("")]
    [InlineData("12345")]
    [InlineData("1234567")]
    [InlineData("GGGGGG")]
    [InlineData("#123456")]
    [InlineData("#12345")]
    [InlineData("0x1234")]
    [InlineData(" 12345")]
    [InlineData("12345 ")]
    [InlineData("+12345")]
    [InlineData("-12345")]
    [InlineData("12 456")]
    [InlineData("12345\n")]
    [InlineData("12345\0")]
    [InlineData("１２３４５６")]
    public void AnythingButSixAsciiHexDigitsIsNotAnRgb(string text)
    {
        Assert.False(PenStyle.TryParseRgb(text, out var rgb));
        Assert.Equal(0, rgb);
        Assert.False(PenStyle.TryParseRgb(null, out _));
    }

    [Fact]
    public void ThePenIsFourTenthsOfAPercentByDefaultAndWidthStepsAreLinear()
    {
        var at = (int width) => new Stroke(StrokeTool.Pen, PenStyle.Default with { Width = width }).WidthPx(10_000);

        Assert.Equal(40f, at(PenStyle.DefaultWidth), 3);
        Assert.Equal(10f, at(5), 3);
        Assert.Equal(200f, at(100), 3);
        Assert.Equal(100f, at(50), 3);
        // 1..4 sit on the 0.1% floor, so the first steps of a slider that began at 1 would do nothing.
        Assert.Equal(10f, at(1), 3);
        Assert.Equal(10f, at(4), 3);
    }

    [Fact]
    public void TheHighlighterIsFiveTimesThePensWidth()
    {
        var at = (int width) => new Stroke(StrokeTool.Highlighter, PenStyle.Default with { Width = width }).WidthPx(10_000);

        Assert.Equal(200f, at(PenStyle.DefaultWidth), 3);
        Assert.Equal(1000f, at(100), 3);
    }

    [Theory]
    [InlineData(StrokeTool.Pen, 100, 255)]
    [InlineData((int)StrokeTool.Pen, 50, 128)]
    [InlineData((int)StrokeTool.Pen, 10, 26)]
    [InlineData((int)StrokeTool.Line, 100, 255)]
    [InlineData((int)StrokeTool.Highlighter, 100, 89)]
    [InlineData((int)StrokeTool.Highlighter, 50, 45)]
    [InlineData((int)StrokeTool.Highlighter, 10, 9)]
    public void AlphaIsTheOpacityAndTheHighlighterMultipliesItsOwn(int tool, int opacity, int alpha)
    {
        // An int, not the internal StrokeTool: a public test method cannot take an internal type.
        var stroke = new Stroke((StrokeTool)tool, PenStyle.Default with { Opacity = opacity });

        Assert.Equal(alpha, stroke.Alpha);
    }

    [Fact]
    public void UndoTakesBackTheLastFinishedStrokeAndNeverTheOneUnderTheFinger()
    {
        var board = Started();
        Draw(board, 1, 1, 2, 2);
        Draw(board, 3, 3, 4, 4);
        Assert.True(board.Pen(5, 5, Down));

        Assert.True(board.Undo());

        Assert.Equal(new NormPoint(1, 1), Assert.Single(board.Strokes).Points[0]);
        Assert.NotNull(board.Active);
        Assert.True(board.Undo());
        Assert.False(board.Undo());
    }

    [Fact]
    public void ClearEmptiesTheBoardAndDiscardsAStrokeInProgress()
    {
        var board = Started();
        Draw(board, 1, 1, 2, 2);
        Assert.True(board.Pen(5, 5, Down));

        Assert.True(board.Clear());

        Assert.Empty(board.Strokes);
        Assert.Null(board.Active);
        Assert.Equal(BoardMode.Annotate, board.Mode);
        Assert.False(board.Pen(6, 6, Move));
    }

    [Fact]
    public void EndAndABeginBothDiscardTheStrokes()
    {
        var board = Started();
        Draw(board, 1, 1, 2, 2);

        board.End();
        Assert.Equal(BoardMode.Off, board.Mode);
        Assert.Empty(board.Strokes);
        Assert.False(board.Pen(1, 1, Down));

        board.Begin(BoardMode.Annotate);
        Draw(board, 1, 1, 2, 2);
        board.Begin(BoardMode.Sign);
        Assert.Empty(board.Strokes);
        Assert.Null(board.Active);
    }

    [Fact]
    public void AHighlighterStrokeIsOnePathHoweverManyPointsItHas()
    {
        var board = Started();
        Assert.True(board.SetTool(StrokeTool.Highlighter));
        Assert.True(board.Pen(100, 100, Down));
        Assert.True(board.Pen(20000, 100, Move));
        Assert.True(board.Pen(100, 100, Move));
        Assert.True(board.Pen(20000, 100, Move));
        Assert.True(board.Pen(100, 100, Up));

        var stroke = Assert.Single(board.Strokes);
        Assert.Equal(StrokeTool.Highlighter, stroke.Tool);
        Assert.Equal(5, stroke.Points.Count);
    }

    [Theory]
    [InlineData(2)]
    [InlineData(3)]
    [InlineData(4)]
    [InlineData(5)]
    public void AShapeRunsFromTheDownPointToTheLatestMove(int toolId)
    {
        var tool = (StrokeTool)toolId;
        var board = Started();
        Assert.True(board.SetTool(tool));
        Assert.True(board.Pen(100, 200, Down));
        Assert.True(board.Pen(300, 400, Move));
        Assert.True(board.Pen(500, 600, Move));
        Assert.True(board.Pen(700, 800, Up));

        Assert.Equal(
            new[] { new NormPoint(100, 200), new NormPoint(700, 800) },
            Assert.Single(board.Strokes).Points);
    }

    [Fact]
    public void WidthsAreASharePerScreenHeightAndNeverBelowOnePixel()
    {
        Assert.Equal(4f, new Stroke(StrokeTool.Pen, PenStyle.Default).WidthPx(1000), 3);
        Assert.Equal(4f, new Stroke(StrokeTool.Arrow, PenStyle.Default).WidthPx(1000), 3);
        Assert.Equal(20f, new Stroke(StrokeTool.Highlighter, PenStyle.Default).WidthPx(1000), 3);
        Assert.Equal(1f, new Stroke(StrokeTool.Pen, PenStyle.Default).WidthPx(100), 3);
    }

    [Fact]
    public void PointsMapTheWholeSpanOntoTheScreen()
    {
        var stroke = new Stroke(StrokeTool.Pen, PenStyle.Default);
        stroke.Points.Add(new NormPoint(0, 0));
        stroke.Points.Add(new NormPoint(65535, 65535));

        var path = stroke.Path(1920, 1080);

        Assert.Equal(new Vector2(0, 0), path[0]);
        Assert.Equal(new Vector2(1919, 1079), path[1]);
    }

    [Fact]
    public void AnArrowHeadIsFourPenWidthsLongAndSitsBehindTheTip()
    {
        var stroke = new Stroke(StrokeTool.Arrow, PenStyle.Default);
        stroke.Points.Add(new NormPoint(0, 32768));
        stroke.Points.Add(new NormPoint(65535, 32768));

        var wings = stroke.ArrowWings(1000, 1000);
        var tip = stroke.Path(1000, 1000)[1];

        Assert.Equal(2, wings.Length);
        foreach (var wing in wings)
        {
            Assert.Equal(16f, Vector2.Distance(wing, tip), 2);
            Assert.True(wing.X < tip.X);
        }

        Assert.Equal(tip.Y, (wings[0].Y + wings[1].Y) / 2f, 2);
        Assert.NotEqual(wings[0].Y, wings[1].Y);
    }

    [Fact]
    public void OnlyAnArrowWithLengthHasAHead()
    {
        var line = new Stroke(StrokeTool.Line, PenStyle.Default);
        line.Points.Add(new NormPoint(0, 0));
        line.Points.Add(new NormPoint(900, 900));
        var still = new Stroke(StrokeTool.Arrow, PenStyle.Default);
        still.Points.Add(new NormPoint(5, 5));
        still.Points.Add(new NormPoint(5, 5));

        Assert.Empty(line.ArrowWings(1000, 1000));
        Assert.Empty(still.ArrowWings(1000, 1000));
        Assert.Empty(new Stroke(StrokeTool.Arrow, PenStyle.Default).ArrowWings(1000, 1000));
    }

    [Fact]
    public void ALaserStrokeKeepsOnlyItsLatestPointAndIsNeverStored()
    {
        var board = Started();
        Assert.True(board.SetTool(StrokeTool.Laser));

        Assert.True(board.Pen(10, 20, Down));
        Assert.True(board.Pen(300, 400, Move));
        Assert.Equal([new NormPoint(300, 400)], board.Active!.Points);

        Assert.True(board.Pen(500, 600, Up));
        Assert.Null(board.Active);
        Assert.Empty(board.Strokes);
    }

    [Fact]
    public void ATrailingLaserKeepsItsLatestPointsTheWidthSetBeforeItAndIsNeverStored()
    {
        long now = 0;
        var board = new StrokeBoard(() => now);
        board.Begin(BoardMode.Annotate);
        Assert.True(board.SetWidth(50));
        Assert.True(board.SetTool(StrokeTool.LaserTrail));

        Assert.True(board.Pen(0, 0, Down));
        for (ushort i = 1; i <= 30; i++)
        {
            now += 10;
            Assert.True(board.Pen(i, i, Move));
        }

        var trail = board.Active!;
        Assert.True(trail.IsLaser);
        Assert.Equal(26, trail.Points.Count);
        Assert.Equal(new NormPoint(30, 30), trail.Points[^1]);
        Assert.Equal(25f, trail.LaserRadiusPx(1000), 3);
        Assert.Equal(10f, new Stroke(StrokeTool.Laser, PenStyle.Default).LaserRadiusPx(1000), 3);

        Assert.True(board.Pen(31, 31, Up));
        Assert.Null(board.Active);
        Assert.Empty(board.Strokes);
    }

    [Fact]
    public void ALaserIsRefusedWhileSigningAndLeavesUndoAlone()
    {
        Assert.False(Started(BoardMode.Sign).SetTool(StrokeTool.Laser));

        var board = Started();
        Draw(board, 1, 1, 5, 5);
        Assert.True(board.SetTool(StrokeTool.Laser));
        Draw(board, 2, 2, 6, 6);

        Assert.Single(board.Strokes);
        Assert.True(board.Undo());
        Assert.Empty(board.Strokes);
    }

    [Fact]
    public void AnEndedBoardLosesALaserInFlight()
    {
        var board = Started();
        Assert.True(board.SetTool(StrokeTool.Laser));
        Assert.True(board.Pen(1, 1, Down));

        board.End();

        Assert.Null(board.Active);
    }
}
