import type { Meta, StoryObj } from '@storybook/react-native-web-vite';
import { View } from 'react-native';
import { useState } from 'react';
import { Body, Button, Caption, Card, Chips, PracticeChip, Segmented, Title } from './ui';
import { Field, Line } from './Field';
import { LanguageSwitch } from './LanguageSwitch';
import { useColors } from '../theme/theme';

// The catalogue of the app's building blocks (ADR-0044). Reuse these before drawing something new.
const meta = { title: 'Components/Basics', parameters: { layout: 'padded' } } satisfies Meta;
export default meta;
type Story = StoryObj<typeof meta>;

export const Typography: Story = {
  render: () => (
    <View style={{ gap: 8 }}>
      <Title>Заголовок экрана</Title>
      <Body>Основной текст: учебные деньги, настоящие термины.</Body>
      <Body bold num>
        12 540,75 SPARK
      </Body>
      <Caption>Подпись: мелкий второстепенный текст</Caption>
    </View>
  ),
};

export const Buttons: Story = {
  render: function Render() {
    const c = useColors();
    return (
      <View style={{ gap: 8 }}>
        <View style={{ flexDirection: 'row' }}>
          <Button title="Основное действие" onPress={() => {}} />
        </View>
        <View style={{ flexDirection: 'row', gap: 8 }}>
          <Button title="Акцент" color={c.accent} onPress={() => {}} />
          <Button title="Второстепенное" color={c.textSecondary} onPress={() => {}} />
        </View>
        <View style={{ flexDirection: 'row', gap: 8 }}>
          <Button title="Опасное" color={c.negative} onPress={() => {}} />
          <Button title="Недоступно" disabled onPress={() => {}} />
        </View>
      </View>
    );
  },
};

export const CardWithLines: Story = {
  render: () => (
    <Card style={{ gap: 8 }}>
      <Caption>Заявка</Caption>
      <Line label="Цена" value="101,50" />
      <Line label="Комиссия" value="0,25" />
      <Line label="Итого" value="1 015,25 SPARK" />
    </Card>
  ),
};

export const Badges: Story = { render: () => <View style={{ flexDirection: 'row' }}><PracticeChip /></View> };

export const SegmentedControl: Story = {
  render: function Render() {
    const [v, setV] = useState<'buy' | 'sell'>('buy');
    return <Segmented value={v} onChange={setV} options={[{ value: 'buy', label: 'Купить' }, { value: 'sell', label: 'Продать' }]} />;
  },
};

export const ChoiceChips: Story = {
  render: function Render() {
    const [v, setV] = useState<'a' | 'b' | 'c' | null>('b');
    return <Chips value={v} onChange={setV} options={[{ value: 'a', label: 'Неделя' }, { value: 'b', label: 'Месяц' }, { value: 'c', label: 'Год' }]} />;
  },
};

export const NumberField: Story = {
  render: function Render() {
    const [v, setV] = useState('10');
    return (
      <View style={{ flexDirection: 'row', gap: 8 }}>
        <Field label="Количество" value={v} onChange={setV} />
        <Field label="Цена" value="101,50" onChange={() => {}} hint="лучшая цена продажи" />
      </View>
    );
  },
};

export const Language: Story = { render: () => <LanguageSwitch /> };
