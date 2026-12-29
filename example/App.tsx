import {
  countdownLayout,
  progressLayout,
  rewardLayout,
  streakLayout,
  traySpecVersion,
  type TrayLayout,
} from '@ajora/notification-tray';
import * as Notifications from 'expo-notifications';
import { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text } from 'react-native';

const CHANNEL = 'reminders';
const HOUR = 60 * 60 * 1000;

const colors = {
  card: ['#ffffff', '#000000'] as [string, string],
  ink: ['#19191b', '#ffffff'] as [string, string],
  accent: '#ffc529',
  countdown: ['#c2410c', '#fb923c'] as [string, string],
};

const LAYOUTS: Record<string, () => TrayLayout> = {
  Streak: () =>
    streakLayout({
      title: '12-day streak 🔥',
      body: 'One short lesson today keeps it alive.',
      countdownLabel: 'Ends in',
      endsAt: Date.now() + 4 * HOUR,
      week: [1, 1, 1, 1, 1, 2, 0],
      weekLabels: ['M', 'T', 'W', 'T', 'F', 'S', 'S'],
      weekDescription: '5 of 7 days done this week',
      image: 'tray_flame',
      colors,
    }),
  Countdown: () =>
    countdownLayout({
      title: 'Biology mock exam',
      body: '60 questions, 2 hours. Have paper and a pen ready.',
      countdownLabel: 'Starts in',
      endsAt: Date.now() + 2 * HOUR,
      image: 'tray_flame',
      colors,
    }),
  Progress: () =>
    progressLayout({
      title: '320 of 500 points',
      body: 'Two more lessons and you reach level 8.',
      value: 320,
      max: 500,
      image: 'tray_flame',
      colors,
    }),
  'Reward, animated': () =>
    rewardLayout({
      title: 'Level 7!',
      body: 'You are among the first 100 to get here this week.',
      image: 'tray_blaze',
      colors,
    }),
  'Broken, shown as standard': () =>
    ({ v: 1, collapsed: { video: 'not a block' } }) as unknown as TrayLayout,
};

async function show(layout: TrayLayout, seconds: number) {
  await Notifications.setNotificationChannelAsync(CHANNEL, {
    name: 'Reminders',
    importance: Notifications.AndroidImportance.HIGH,
  });
  const { granted } = await Notifications.requestPermissionsAsync();
  if (!granted) return 'Notifications are turned off for this app.';
  await Notifications.scheduleNotificationAsync({
    content: {
      title: '12-day streak 🔥',
      body: 'One short lesson today keeps it alive.',
      data: { tray: layout },
    },
    trigger: {
      type: Notifications.SchedulableTriggerInputTypes.TIME_INTERVAL,
      seconds,
      channelId: CHANNEL,
    },
  });
  return `It will show in ${seconds} s. Close the app to see that it needs none of it running.`;
}

Notifications.setNotificationHandler({
  handleNotification: async () => ({
    shouldShowBanner: true,
    shouldShowList: true,
    shouldPlaySound: false,
    shouldSetBadge: false,
  }),
});

export default function App() {
  const [status, setStatus] = useState(
    traySpecVersion ? `Draws layout version ${traySpecVersion}` : 'This build has no native part.'
  );
  return (
    <ScrollView contentContainerStyle={styles.page}>
      <Text style={styles.title}>Notification tray</Text>
      <Text style={styles.status}>{status}</Text>
      {Object.entries(LAYOUTS).map(([name, layout]) => (
        <Pressable
          key={name}
          accessibilityRole="button"
          style={styles.button}
          onPress={() => show(layout(), 5).then(setStatus, (error) => setStatus(String(error)))}>
          <Text style={styles.label}>{name}</Text>
        </Pressable>
      ))}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  page: { flexGrow: 1, gap: 12, padding: 24, paddingTop: 80, backgroundColor: '#ffffff' },
  title: { fontSize: 28, fontWeight: '700' },
  status: { fontSize: 15, color: '#55555c', marginBottom: 12 },
  button: { backgroundColor: '#19191b', borderRadius: 12, padding: 16 },
  label: { color: '#ffffff', fontSize: 16, fontWeight: '600' },
});
