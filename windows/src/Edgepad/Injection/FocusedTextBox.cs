using System.Runtime.InteropServices;
using Edgepad.Dispatch;

namespace Edgepad.Injection;

/// <summary>
/// Whether the element with the keyboard's focus is an editable text box, asked of UI Automation once. Only the answer
/// leaves here: never its text, name, window or whether it holds a password. Slow or throwing in a hung app, so it is
/// only ever called by <see cref="TextBoxWatch"/>.
/// </summary>
internal static class FocusedTextBox
{
    private const int ControlType = 30003;
    private const int TextAvailable = 30040;
    private const int ValueAvailable = 30043;
    private const int ValueReadOnly = 30046;
    private const int LegacyState = 30096;

    public static bool Editable()
    {
        var automation = (IUIAutomation)new CUIAutomation();
        var element = automation.GetFocusedElement();
        if (element is null)
        {
            return false;
        }

        bool Flag(int property) => element.GetCurrentPropertyValue(property) is true;
        int Number(int property) => element.GetCurrentPropertyValue(property) is int number ? number : 0;
        return TextBoxRules.Uia(Number(ControlType), Flag(ValueAvailable), Flag(ValueReadOnly), Flag(TextAvailable), Number(LegacyState));
    }

    [ComImport, Guid("ff48dba4-60ef-4201-aa87-54103eef594e")]
    private class CUIAutomation;

    // Only the slot asked for is declared for real; the ones before it hold its place and are never called.
    [ComImport, Guid("30cbe57d-d9d0-452a-ab13-7ac5ac4825ee"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IUIAutomation
    {
        void CompareElements();

        void CompareRuntimeIds();

        void GetRootElement();

        void ElementFromHandle();

        void ElementFromPoint();

        IUIAutomationElement? GetFocusedElement();
    }

    [ComImport, Guid("d22108aa-8ac5-49a5-837b-37bbb3d7591e"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IUIAutomationElement
    {
        void SetFocus();

        void GetRuntimeId();

        void FindFirst();

        void FindAll();

        void FindFirstBuildCache();

        void FindAllBuildCache();

        void BuildUpdatedCache();

        [return: MarshalAs(UnmanagedType.Struct)]
        object? GetCurrentPropertyValue(int propertyId);
    }
}
