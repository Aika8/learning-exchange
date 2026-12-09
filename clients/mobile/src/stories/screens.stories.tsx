import type { Meta, StoryObj } from '@storybook/react-native-web-vite';
import Login from '../app/login';
import Home from '../app/home';
import Settings from '../app/settings';
import { me } from './fixtures';

// Whole screens with fixed data (ADR-0044): what the screenshot check compares. Each story seeds the query cache,
// so nothing reaches the backend.
const meta = { title: 'Screens', parameters: { layout: 'fullscreen' } } satisfies Meta;
export default meta;
type Story = StoryObj<typeof meta>;

export const LoginScreen: Story = { name: 'Login', render: () => <Login />, parameters: { path: '/login' } };
export const HomeScreen: Story = { name: 'Home', render: () => <Home />, parameters: { path: '/home', queries: [[['me'], me]] } };
export const SettingsScreen: Story = { name: 'Settings', render: () => <Settings />, parameters: { path: '/settings', queries: [[['me'], me]] } };
