using System.Globalization;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using Edgepad.Net;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// A fake phone for the end-to-end workflow: the laptop apps (Linux, Mac) run for real and this test, the phone's half
/// of EDGL1 over a real socket, pairs with them or resumes. It is skipped unless <c>EDGEPAD_E2E_MODE</c> is set, so
/// the normal test job never runs it. Variables: MODE (<c>pair</c> or <c>resume</c>), HOST (<c>host:port</c>, default
/// 127.0.0.1:47321), STATE (a file: phone id, laptop id, pairing key, device id, one per line; pair writes it, resume
/// reads it), CODE_OUT (pair: the file the six digits go to), ACTION (optional action id to run after the hello).
/// The pairing key goes only to the state file, never to the output.
/// </summary>
public sealed class E2ePhone
{
    private const string Prefix = "EDGEPAD_E2E_";

    // The owner has 60 s to type the code, plus grace (docs/PROTOCOL.md).
    private static readonly TimeSpan Patience = TimeSpan.FromSeconds(90);

    [Fact]
    public void Run()
    {
        var mode = Env("MODE");
        Assert.SkipUnless(!string.IsNullOrEmpty(mode), "Set EDGEPAD_E2E_MODE to run the end-to-end phone.");
        if (string.IsNullOrEmpty(mode))
        {
            return;
        }

        var state = Env("STATE") ?? throw new InvalidOperationException("EDGEPAD_E2E_STATE is not set");
        var hostPort = (Env("HOST") ?? "127.0.0.1:47321").Split(':');
        var host = hostPort[0];
        var port = int.Parse(hostPort[1], CultureInfo.InvariantCulture);

        // One mode per connection: each opens with its own "EDGL" header, so INFO gets a connection of its own.
        byte[] laptopId;
        using (var info = Connect(host, port))
        {
            laptopId = LinkInitiator.Info(info.GetStream()).LaptopId;
        }

        using var client = Connect(host, port);
        using var link = client.GetStream();
        string deviceId;
        Initiated phone;
        if (mode == "pair")
        {
            var phoneId = RandomNumberGenerator.GetBytes(LinkWire.IdLength);
            deviceId = Convert.ToHexStringLower(RandomNumberGenerator.GetBytes(LinkWire.IdLength));
            var codeOut = Env("CODE_OUT") ?? throw new InvalidOperationException("EDGEPAD_E2E_CODE_OUT is not set");
            phone = LinkInitiator.Pair(link, phoneId, "E2E Phone", code => File.WriteAllText(codeOut, code, Encoding.ASCII));
            Assert.Equal(LinkWire.StatusOk, phone.Status);
            File.WriteAllLines(state, [Convert.ToHexStringLower(phoneId), Convert.ToHexStringLower(laptopId), Convert.ToBase64String(phone.PairingKey), deviceId], Encoding.ASCII);
        }
        else
        {
            var saved = File.ReadAllLines(state, Encoding.ASCII);
            deviceId = saved[3];
            phone = LinkInitiator.Resume(link, Convert.FromHexString(saved[0]), Convert.FromHexString(saved[1]), Convert.FromBase64String(saved[2]));
            Assert.True(phone.Status == LinkWire.StatusOk, $"The laptop refused the resume with status {phone.Status} (3 means it does not know this phone)");
        }

        Assert.NotNull(phone.Secure);
        using var secure = phone.Secure;
        var frames = new FrameStream(secure, secure);
        frames.Send(new Hello(ProtocolConstants.Version));
        Assert.True(Acknowledged(frames), "No HELLO_ACK within ten frames");
        frames.Send(new Text((byte)TextKind.DeviceId, deviceId));
        if (byte.TryParse(Env("ACTION"), NumberStyles.None, CultureInfo.InvariantCulture, out var action))
        {
            frames.Send(new RunAction(action));
        }

        // Time for the laptop to take the device id and the action before the socket closes.
        Thread.Sleep(TimeSpan.FromSeconds(2));
    }

    private static string? Env(string name) => Environment.GetEnvironmentVariable(Prefix + name);

    private static TcpClient Connect(string host, int port)
    {
        var client = new TcpClient { ReceiveTimeout = (int)Patience.TotalMilliseconds };
        try
        {
            client.Connect(host, port);
            return client;
        }
        catch
        {
            client.Dispose();
            throw;
        }
    }

    private static bool Acknowledged(FrameStream frames)
    {
        for (var i = 0; i < 10; i++)
        {
            if (frames.ReadFrame() is HelloAck)
            {
                return true;
            }
        }

        return false;
    }
}
