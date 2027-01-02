/// The two independent sets of editor tips (`onboarding`, "Editor basics tips
/// are shown once" and "Model editing tips are shown once").
enum EditorTipSet { basics, editing }

/// The tip on screen: [step] of three in its [set].
typedef EditorTip = ({EditorTipSet set, int step});

const kEditorTipSteps = 3;
