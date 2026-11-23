import ConsoleLayout from '@/layouts/ConsoleLayout'
import { navigation } from '@/navigation'
import HomePage from '@/pages/HomePage'
import NotFoundPage from '@/pages/NotFoundPage'
import PlaceholderPage from '@/pages/PlaceholderPage'
import { Route, Routes } from 'react-router'
import { AppEntryGate } from './components/AppEntryGate'
import AccessPlaceholderPage from '@/pages/AccessPlaceholderPage'

export default function App() {
  return (
    <AppEntryGate>
      <Routes>
        <Route path="/setup" element={<AccessPlaceholderPage mode="setup" />} />
        <Route path="/login" element={<AccessPlaceholderPage mode="login" />} />
        <Route element={<ConsoleLayout />}>
          <Route index element={<HomePage />} />
          {navigation
            .filter((item) => item.id !== 'home')
            .map((item) => (
              <Route
                key={item.id}
                path={item.path}
                element={
                  <PlaceholderPage title={item.label} icon={item.icon} />
                }
              />
            ))}
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </AppEntryGate>
  )
}
