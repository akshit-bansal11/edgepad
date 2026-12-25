using System.Text.Json;

namespace Edgepad.DesktopApp;

/// <summary>Which sections of the snapshot differ from what was last sent. UI thread only.</summary>
internal sealed class DesktopSections
{
    private readonly Dictionary<string, string> sent = [];

    /// <summary>Takes <paramref name="snapshot"/> as sent whole.</summary>
    public void Reset(DesktopSnapshot snapshot)
    {
        sent.Clear();
        _ = Changes(snapshot);
    }

    public IReadOnlyList<UpdateMessage> Changes(DesktopSnapshot snapshot)
    {
        var changed = new List<UpdateMessage>();
        foreach (var section in JsonSerializer.SerializeToElement(snapshot, DesktopJson.Default.DesktopSnapshot).EnumerateObject())
        {
            var text = section.Value.GetRawText();
            if (!sent.TryGetValue(section.Name, out var old) || old != text)
            {
                sent[section.Name] = text;
                changed.Add(new UpdateMessage(section.Name, section.Value.Clone()));
            }
        }

        return changed;
    }
}
