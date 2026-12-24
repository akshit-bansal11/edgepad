using System.Runtime.CompilerServices;
using Edgepad.Dispatch;
using Edgepad.Macros;
using Edgepad.Net;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// What a guest phone (player 2) can cause: nothing beyond the gamepad. The frame types are found by reflection, so
/// one added to the protocol is walked here without anyone remembering to.
/// </summary>
public sealed class GuestGateTests
{
    private static readonly Type[] FrameTypes =
        [.. typeof(Frame).Assembly.GetTypes().Where(t => t.IsSubclassOf(typeof(Frame)) && !t.IsAbstract)];

    [Fact]
    public void OnlyPingPadStateAndRunActionCanPassByType()
    {
        Assert.Contains(typeof(XferBegin), FrameTypes);
        var passing = FrameTypes.Where(t => GuestGate.Allows(Blank(t))).Select(t => t.Name).Order();

        // A blank RunAction is id 0, which is no allowed action.
        Assert.Equal([nameof(PadState), nameof(Ping)], passing);
    }

    [Fact]
    public void OfEveryActionIdOnlyThePadsAndGoodbyePass()
    {
        var passing = Enumerable.Range(0, 256).Where(id => GuestGate.Allows(new RunAction((byte)id)));

        Assert.Equal(
            new[] { (int)ActionId.PadAttach, (int)ActionId.PadDetach, (int)ActionId.Goodbye }.Order(),
            passing);
    }

    [Fact]
    public void EveryFrameTypeReachesNothingButThePad()
    {
        var platform = new PadOnlyPlatform();
        var dispatcher = new Dispatcher(platform, new NoMacros());
        List<Frame> sent = [];
        List<Frame> frames =
        [
            .. FrameTypes.Where(t => t != typeof(RunAction) && t != typeof(Text)).Select(Blank),
            .. Enumerable.Range(0, 256).Select(id => new RunAction((byte)id)),
            .. Enumerable.Range(0, 256).Select(kind => new Text((byte)kind, "a")),
        ];

        foreach (var frame in frames)
        {
            _ = GuestGate.Handle(frame, dispatcher, sent.Add);
        }

        Assert.Equal(["Pad", "AttachPad", "DetachPad"], platform.Calls);
        Assert.IsType<Pong>(Assert.Single(sent));
    }

    private static Frame Blank(Type type) => (Frame)RuntimeHelpers.GetUninitializedObject(type);

    /// <summary>Writes down the pad calls; every other call fails the test, which the dispatcher would otherwise swallow.</summary>
    private sealed class PadOnlyPlatform : IPlatform
    {
        public List<string> Calls { get; } = [];

        public void Move(int dx, int dy) => Calls.Add("Move");

        public void Button(byte id, bool down) => Calls.Add("Button");

        public void Scroll(int dx, int dy) => Calls.Add("Scroll");

        public void Zoom(int delta) => Calls.Add("Zoom");

        public void Type(string text) => Calls.Add("Type");

        public void Key(ushort code, bool down) => Calls.Add("Key");

        public bool Run(ActionId id) => Record("Run");

        public bool Set(ControlId control, byte percent) => Record("Set");

        public bool Seek(int seconds) => Record("Seek");

        public bool Pad(PadState state) => Record("Pad");

        public bool Pen(Pen pen) => Record("Pen");

        public bool PenRgb(int rgb) => Record("PenRgb");

        public string AttachPad()
        {
            Calls.Add("AttachPad");
            return PadStatus.Ready;
        }

        public string DetachPad()
        {
            Calls.Add("DetachPad");
            return PadStatus.Ready;
        }

        private bool Record(string call)
        {
            Calls.Add(call);
            return true;
        }
    }

    private sealed class NoMacros : IMacroRunner
    {
        public bool Run(int index) => throw new InvalidOperationException("a guest ran a macro");

        public bool Close(int index) => throw new InvalidOperationException("a guest closed a macro");

        public bool LaunchScene(int folder) => throw new InvalidOperationException("a guest ran a scene");
    }
}
