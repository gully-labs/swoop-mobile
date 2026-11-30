/**
 * Expo sample. Typechecked on the build box; NOT run on a phone or simulator there.
 * Test mode by default (no network, a grey "Test ad" unit). Put your app Spot key in SITE_KEY and set TEST to false for real units.
 * The banner sits below the first screen on purpose: units open only while off screen, so nothing you see ever moves.
 */
import React, { useState } from 'react'
import { Button, SafeAreaView, ScrollView, Text, View } from 'react-native'
import { Swoop, SwoopBanner } from '@swoopads/react-native'

const SITE_KEY = 'pk_sample_test'
const TEST = true
Swoop.init({ siteKey: SITE_KEY, testMode: TEST, appId: 'xyz.swoopads.sample.expo' })

export default function App() {
  const [screen, setScreen] = useState<'feed' | 'checkout'>('feed')
  return (
    <SafeAreaView style={{ flex: 1 }}>
      <ScrollView contentContainerStyle={{ padding: 16, gap: 12 }}>
        <Text>Swoop sample. Test mode: {String(TEST)}. Screen: {screen}. Scroll down for the banner.</Text>
        <Button title="Earn rewards (offers screen)" onPress={() => Swoop.openOffers()} />
        <Button title={screen === 'feed' ? 'Go to checkout (never shows a unit)' : 'Back to the feed'} onPress={() => setScreen(screen === 'feed' ? 'checkout' : 'feed')} />
        {Array.from({ length: 40 }, (_, i) => <Text key={i}>Screen content {i}</Text>)}
        {/* a money screen name is refused before anything loads: the banner stays at height 0 */}
        <View><SwoopBanner key={screen} screen={screen} size={{ width: 320, height: 50 }} /></View>
        {Array.from({ length: 20 }, (_, i) => <Text key={`m${i}`}>More content {i}</Text>)}
      </ScrollView>
    </SafeAreaView>
  )
}
