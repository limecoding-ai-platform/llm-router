import ConsoleLayout from '@/layouts/ConsoleLayout'
import { navigation } from '@/navigation'
import HomePage from '@/pages/HomePage'
import NotFoundPage from '@/pages/NotFoundPage'
import PlaceholderPage from '@/pages/PlaceholderPage'
import { Route, Routes } from 'react-router'

export default function App() {
  return (
    <Routes>
      <Route element={<ConsoleLayout />}>
        <Route index element={<HomePage />} />
        {navigation
          .filter((item) => item.id !== 'home')
          .map((item) => (
            <Route
              key={item.id}
              path={item.path}
              element={<PlaceholderPage title={item.label} icon={item.icon} />}
            />
          ))}
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}
