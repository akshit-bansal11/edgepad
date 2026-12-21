using System.Diagnostics.CodeAnalysis;
using System.Text;
using System.Text.Unicode;
using Edgepad.Protocol;

namespace Edgepad.Notify;

/// <summary>
/// One notification from the phone (BLOB 9), decoded and trusted no further than <see cref="NotifyMessage"/>'s own caps.
/// The phone is not trusted to have folded its text: every field is cut and folded again here, so the laptop shows at most
/// what <see cref="NotifyMessage.Encode"/> could have sent. Held in memory only for as long as it takes to show; never
/// written to disk or the log.
/// </summary>
/// <param name="Id">The phone's handle for it, echoed in a TEXT 52 reply: 1 to <see cref="MaxIdLength"/> ASCII letters, digits, '-' or '_'.</param>
/// <param name="CanReply">Flag "r": the phone's notification has a reply action.</param>
internal sealed record PhoneNotification(string Id, bool CanReply, string App, string Title, string Body)
{
    public const int MaxIdLength = 32;

    /// <summary>The flags field is lowercase letters; ones this laptop does not know are ignored, so the phone can add more.</summary>
    public const int MaxFlags = 8;

    /// <summary>
    /// Reads a label <c>id/flags</c> and a body <c>app LF title LF body</c>. False for a malformed label, a body over
    /// <see cref="NotifyMessage.MaxBytes"/>, bytes that are not UTF-8, a missing LF, or a title and body with nothing to show.
    /// </summary>
    public static bool TryDecode(string label, ReadOnlySpan<byte> data, [NotNullWhen(true)] out PhoneNotification? notification)
    {
        notification = null;
        var slash = label.IndexOf('/');
        if (slash is < 1 or > MaxIdLength || data.Length > NotifyMessage.MaxBytes || !Utf8.IsValid(data))
        {
            return false;
        }

        var id = label[..slash];
        var flags = label[(slash + 1)..];
        if (!id.All(c => char.IsAsciiLetterOrDigit(c) || c is '-' or '_')
            || flags.Length > MaxFlags
            || !flags.All(char.IsAsciiLetterLower))
        {
            return false;
        }

        // Three parts at most, so a line feed inside the body stays in the body and is folded to a space with the rest.
        var parts = Encoding.UTF8.GetString(data).Split('\n', 3);
        if (parts.Length != 3)
        {
            return false;
        }

        var title = NotifyMessage.Fold(parts[1], NotifyMessage.MaxTitleCodePoints);
        var body = NotifyMessage.Fold(parts[2], NotifyMessage.MaxBodyCodePoints);
        if (string.IsNullOrWhiteSpace(title) && string.IsNullOrWhiteSpace(body))
        {
            return false;
        }

        notification = new PhoneNotification(id, flags.Contains('r'), NotifyMessage.Fold(parts[0], NotifyMessage.MaxAppCodePoints), title, body);
        return true;
    }

    /// <summary>
    /// The TEXT 52 NOTIFY_REPLY value for this notification: the id, a tab, then the text cut to the body's cap with control characters as
    /// spaces, and to what a frame holds, on a whole character (grapheme), so what goes out is what fits and never half a character.
    /// </summary>
    public string Reply(string text)
    {
        var head = $"{Id}\t";
        var room = FrameCodec.MaxTextBytes - Encoding.UTF8.GetByteCount(head);
        var kept = new StringBuilder();
        var bytes = 0;
        var elements = System.Globalization.StringInfo.GetTextElementEnumerator(NotifyMessage.Fold(text, NotifyMessage.MaxBodyCodePoints));
        while (elements.MoveNext())
        {
            var element = (string)elements.Current;
            bytes += Encoding.UTF8.GetByteCount(element);
            if (bytes > room)
            {
                break;
            }

            kept.Append(element);
        }

        return head + kept;
    }
}
