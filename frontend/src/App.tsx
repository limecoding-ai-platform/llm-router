import ConsoleLayout from '@/layouts/ConsoleLayout'
import { navigation } from '@/navigation'
import HomePage from '@/pages/HomePage'
import NotFoundPage from '@/pages/NotFoundPage'
import PlaceholderPage from '@/pages/PlaceholderPage'
import { Route, Routes } from 'react-router'
import { AppEntryGate } from './components/AppEntryGate'
import SetupPage from '@/pages/SetupPage'
import LoginPage from '@/pages/LoginPage'
import AdminCreatePage from '@/pages/AdminCreatePage'
import { SessionProvider } from '@/components/SessionProvider'
import RequireSession from '@/components/RequireSession'

export default function App() {
  return (
    <AppEntryGate>
      <SessionProvider>
        <Routes>
          <Route path="/setup" element={<SetupPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/master/login" element={<LoginPage master />} />
          <Route element={<RequireSession />}>
            <Route element={<ConsoleLayout />}>
              <Route index element={<HomePage />} />
              <Route path="/admins/new" element={<AdminCreatePage />} />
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
          </Route>
        </Routes>
      </SessionProvider>
    </AppEntryGate>
  )
}
