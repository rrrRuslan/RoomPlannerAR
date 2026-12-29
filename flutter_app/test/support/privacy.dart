import 'package:flutter_test/flutter_test.dart';

import 'guide_screens.dart';

/// Opens Privacy the way a user does: from the guide menu.
Future<void> openPrivacy(WidgetTester tester) async {
  await tester.ensureVisible(find.text('Privacy').last);
  await tester.pump();
  await tester.tap(find.text('Privacy').last);
  await settleGuide(tester);
}
