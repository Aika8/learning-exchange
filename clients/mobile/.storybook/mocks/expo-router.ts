// Stand-in for expo-router inside Storybook: navigation does nothing, the current path comes from the story.
export let currentPath = '/home';
export const setPath = (p: string) => {
  currentPath = p;
};
const noop = () => undefined;
export const router = { push: noop, replace: noop, back: noop, navigate: noop, setParams: noop };
export const usePathname = () => currentPath;
export const useLocalSearchParams = () => ({});
export const useRouter = () => router;
export const Link = ({ children }: { children: unknown }) => children;
